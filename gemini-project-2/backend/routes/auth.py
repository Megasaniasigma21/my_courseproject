"""Профиль Android с идентификатором владельца локальных загрузок."""

from hashlib import sha256

from fastapi import APIRouter, Depends, Request, Response

from auth.dependencies import get_current_uid
from auth.router import me

router = APIRouter(tags=["Android profile"])


@router.get("/profile")
def mobile_profile(request: Request, response: Response, uid: str = Depends(get_current_uid)):
    profile = me(request, uid)
    response.headers["Cache-Control"] = "no-store"
    owner_id = sha256(f"bochflix-android:{uid}".encode()).hexdigest()
    return {"id": owner_id, "name": profile.username, "role": profile.role}
