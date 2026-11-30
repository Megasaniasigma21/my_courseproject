"""Server-side accounts and cookie-based JWT sessions."""
import hashlib
import hmac
import os
import secrets
import time
from functools import lru_cache

import jwt
from cryptography.fernet import Fernet
from fastapi import APIRouter, Depends, HTTPException, Request, Response
from pydantic import BaseModel, Field
from sqlalchemy import or_
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from backend.config import settings
from backend.database import get_db
from backend.models import AuthSession, User

ITERATIONS = 600_000
ACCESS_COOKIE = "bochkino_access"
REFRESH_COOKIE = "bochkino_refresh"
ACCESS_TTL = 60 * 60
REFRESH_TTL = 14 * 24 * 60 * 60
ISSUER = "bochkino-backend"


def require_same_origin(request: Request) -> None:
    origin = request.headers.get("origin")
    if origin and origin != str(request.base_url).rstrip("/"):
        raise HTTPException(403, "Запрос с другого источника запрещён")


router = APIRouter(prefix="/auth", tags=["Accounts"], dependencies=[Depends(require_same_origin)])


@lru_cache
def profile_key() -> bytes:
    configured = os.environ.get("PROFILE_ENCRYPTION_KEY")
    if configured:
        return configured.encode("ascii")
    path = settings.DB_PATH.parent / "profile.key"
    try:
        with path.open("xb") as output:
            output.write(Fernet.generate_key())
    except FileExistsError:
        pass
    return path.read_bytes()


def email_digest(email: str) -> str:
    return hmac.new(profile_key(), email.strip().lower().encode(), hashlib.sha256).hexdigest()


def hash_password(password: str, salt: bytes | None = None) -> str:
    salt = salt or secrets.token_bytes(16)
    digest = hashlib.pbkdf2_hmac("sha256", password.encode(), salt, ITERATIONS)
    return f"pbkdf2_sha256${ITERATIONS}${salt.hex()}${digest.hex()}"


def verify_password(password: str, stored: str) -> bool:
    try:
        algorithm, iterations, salt, digest = stored.split("$")
        if algorithm != "pbkdf2_sha256" or int(iterations) != ITERATIONS:
            return False
        return hmac.compare_digest(hash_password(password, bytes.fromhex(salt)), stored)
    except ValueError:
        return False


class Login(BaseModel):
    email: str = Field(min_length=3, max_length=254)
    password: str = Field(min_length=6, max_length=256)


class Registration(Login):
    name: str = Field(min_length=1, max_length=100)


def profile(user: User) -> dict:
    cipher = Fernet(profile_key())
    return {"id": user.id, "name": cipher.decrypt(user.name_encrypted.encode()).decode(),
            "email": cipher.decrypt(user.email_encrypted.encode()).decode()}


def signing_key() -> bytes:
    return hmac.digest(profile_key(), b"Bochkino JWT signing key v1", "sha256")


def make_token(kind: str, user_id: int, session_id: str, issued_at: int, expires_at: int) -> str:
    return jwt.encode({
        "iss": ISSUER, "aud": f"bochkino-{kind}", "sub": str(user_id), "sid": session_id,
        "jti": secrets.token_hex(16), "iat": issued_at, "exp": expires_at,
    }, signing_key(), algorithm="HS256")


def read_token(token: str | None, kind: str) -> dict | None:
    if not token:
        return None
    try:
        claims = jwt.decode(token, signing_key(), algorithms=["HS256"], issuer=ISSUER,
                            audience=f"bochkino-{kind}", options={
                                "require": ["iss", "aud", "sub", "sid", "jti", "iat", "exp"],
                                "strict_aud": True,
                            })
        if not isinstance(claims["sid"], str) or not claims["sub"].isascii() or not claims["sub"].isdecimal():
            return None
        return claims
    except jwt.InvalidTokenError:
        return None


def unauthorized() -> HTTPException:
    return HTTPException(401, "Войдите в аккаунт", headers={"Cache-Control": "no-store"})


def token_digest(token: str) -> str:
    return hashlib.sha256(token.encode()).hexdigest()


def cookie_options(request: Request) -> dict:
    secure = settings.AUTH_COOKIE_SECURE or request.url.scheme == "https"
    return {"httponly": True, "samesite": "strict", "secure": secure}


def set_session_cookies(request: Request, response: Response, access: str, refresh: str, refresh_max_age: int) -> None:
    options = cookie_options(request)
    response.set_cookie(ACCESS_COOKIE, access, path="/api", max_age=ACCESS_TTL, **options)
    response.set_cookie(REFRESH_COOKIE, refresh, path="/api/auth", max_age=refresh_max_age, **options)
    response.headers["Cache-Control"] = "no-store"


def session_rows(db: Session, claims: dict, now: int):
    return db.query(AuthSession).filter_by(session_id=claims["sid"], user_id=int(claims["sub"])).filter(
        AuthSession.expires_at > now
    )


@router.post("/register", status_code=201)
def register(data: Registration, db: Session = Depends(get_db)):
    email = data.email.strip().lower()
    if "@" not in email or not data.name.strip():
        raise HTTPException(422, "Проверьте имя и электронную почту")
    cipher = Fernet(profile_key())
    user = User(email_digest=email_digest(email), email_encrypted=cipher.encrypt(email.encode()).decode(),
                name_encrypted=cipher.encrypt(data.name.strip().encode()).decode(),
                password_hash=hash_password(data.password))
    db.add(user)
    try:
        db.commit()
    except IntegrityError:
        db.rollback()
        raise HTTPException(409, "Этот адрес уже зарегистрирован")
    return {"status": "created"}


@router.post("/login")
def login(data: Login, request: Request, response: Response, db: Session = Depends(get_db)):
    user = db.query(User).filter_by(email_digest=email_digest(data.email)).first()
    # Perform password derivation even for unknown addresses.
    stored = user.password_hash if user else f"pbkdf2_sha256${ITERATIONS}${'00' * 16}${'00' * 32}"
    valid = verify_password(data.password, stored)
    if not user or not valid:
        raise HTTPException(401, "Аккаунт не найден или пароль неверный")
    now = int(time.time())
    session_id = secrets.token_hex(16)
    access = make_token("access", user.id, session_id, now, now + ACCESS_TTL)
    refresh = make_token("refresh", user.id, session_id, now, now + REFRESH_TTL)
    user_profile = profile(user)
    db.query(AuthSession).filter(or_(AuthSession.expires_at <= now, AuthSession.session_id.is_(None))).delete()
    db.add(AuthSession(token_hash=token_digest(refresh), session_id=session_id, user_id=user.id,
                       expires_at=now + REFRESH_TTL))
    db.commit()
    set_session_cookies(request, response, access, refresh, REFRESH_TTL)
    return {"user": user_profile}


@router.post("/refresh", status_code=204)
def refresh_session(request: Request, db: Session = Depends(get_db)):
    refresh = request.cookies.get(REFRESH_COOKIE, "")
    claims = read_token(refresh, "refresh")
    if claims is None:
        raise unauthorized()
    now = int(time.time())
    user_id, session_id, expiry = int(claims["sub"]), claims["sid"], claims["exp"]
    if expiry <= now:
        raise unauthorized()
    new_refresh = make_token("refresh", user_id, session_id, now, expiry)
    rows = session_rows(db, claims, now)
    changed = rows.filter_by(token_hash=token_digest(refresh)).update(
        {AuthSession.token_hash: token_digest(new_refresh)}, synchronize_session=False
    )
    if not changed or db.get(User, user_id) is None:
        # A previously rotated token is a replay. Revoke this session, including its access JWTs.
        rows.delete()
        db.commit()
        raise unauthorized()
    access = make_token("access", user_id, session_id, now, now + ACCESS_TTL)
    db.commit()
    response = Response(status_code=204)
    set_session_cookies(request, response, access, new_refresh, expiry - now)
    return response


def current_user(request: Request, db: Session = Depends(get_db), _: None = Depends(require_same_origin)) -> User:
    claims = read_token(request.cookies.get(ACCESS_COOKIE), "access")
    if claims is None or not session_rows(db, claims, int(time.time())).first():
        raise unauthorized()
    user = db.get(User, int(claims["sub"]))
    if user is None:
        raise unauthorized()
    return user


@router.get("/me")
def me(response: Response, user: User = Depends(current_user)):
    response.headers["Cache-Control"] = "no-store"
    return profile(user)


@router.post("/logout", status_code=204)
def logout(request: Request, db: Session = Depends(get_db)):
    now = int(time.time())
    refresh = request.cookies.get(REFRESH_COOKIE, "")
    claims = read_token(refresh, "refresh")
    if claims is not None:
        session_rows(db, claims, now).filter_by(token_hash=token_digest(refresh)).delete()
    access_claims = read_token(request.cookies.get(ACCESS_COOKIE), "access")
    if access_claims is not None:
        session_rows(db, access_claims, now).delete()
    db.commit()
    response = Response(status_code=204, headers={"Cache-Control": "no-store"})
    options = cookie_options(request)
    response.delete_cookie(ACCESS_COOKIE, path="/api", **options)
    response.delete_cookie(REFRESH_COOKIE, path="/api/auth", **options)
    return response
