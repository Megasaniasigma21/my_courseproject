import re, shutil, copy, os
from pathlib import Path
from docx import Document
from docx.shared import Pt, Inches, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.enum.table import WD_ROW_HEIGHT_RULE
from docx.oxml.ns import qn
from docx.oxml import OxmlElement

ROOT=Path(r'C:\My_corseproject')
REVIEW=ROOT/'_docx_review'
ASSIGNMENT=Path(r'C:\Users\Пользователь\Downloads\Telegram Desktop\Zadanie_k_kursovoy_rabote.docx')
APPLICATION=Path(r'C:\Users\Пользователь\Downloads\Telegram Desktop\Заявление на курсовую работу.docx')
OUT_ASSIGNMENT=REVIEW/'filled_assignment.docx'
OUT_APPLICATION=REVIEW/'filled_application.docx'
FONT='Segoe Script'

student='Карандашов Александр Александрович'
group='ИБ-125'
topic='Android-приложение «Онлайн-кинотеатр»'
supervisor='Сергей Николаевич Матвеев, старший преподаватель'

def format_run(run, size=12.5):
    run.font.name=FONT
    run.font.size=Pt(size)
    run.font.color.rgb=RGBColor(0,0,0)
    rpr=run._element.get_or_add_rPr()
    rfonts=rpr.rFonts
    if rfonts is None:
        rfonts=rpr.get_or_add_rFonts()
    for key in ('ascii','hAnsi','cs','eastAsia'):
        rfonts.set(qn('w:'+key),FONT)

def clear_runs(p):
    for r in list(p.runs):
        r._element.getparent().remove(r._element)

def add_answer_rule(p):
    ppr=p._p.get_or_add_pPr()
    borders=ppr.find(qn('w:pBdr'))
    if borders is None:
        borders=OxmlElement('w:pBdr')
        later=('tabs','spacing','ind','contextualSpacing','mirrorIndents','jc',
               'textDirection','textAlignment','outlineLvl','divId','cnfStyle',
               'rPr','sectPr','pPrChange')
        insert_at=next((i for i,child in enumerate(ppr)
                        if child.tag.rsplit('}',1)[-1] in later),len(ppr))
        ppr.insert(insert_at,borders)
    bottom=borders.find(qn('w:bottom'))
    if bottom is None:
        bottom=OxmlElement('w:bottom')
        borders.append(bottom)
    for key,val in [('val','single'),('sz','4'),('space','0'),('color','000000')]:
        bottom.set(qn('w:'+key),val)

def replace_placeholder(p, value, size=12.5, narrative=False, prefix_space=False):
    original=p.text.strip()
    line_only=bool(original) and set(original)=={'_'}
    runs=list(p.runs)
    run=next((r for r in runs if '_' in r.text),None)
    val=(' ' if prefix_space else '')+value
    if run is not None:
        match=re.search(r'_+',run.text)
        before=run.text[:match.start()]
        after=run.text[match.end():]
        run.text=before
        for other in runs:
            if other is not run and '_' in other.text:
                other.text=other.text.replace('_','')
        answer=p.add_run(val)
        run._r.addnext(answer._r)
        format_run(answer,size)
        if after:
            trailing=p.add_run(after)
            answer._r.addnext(trailing._r)
    else:
        clear_runs(p)
        answer=p.add_run(val)
        format_run(answer,size)
    if line_only:
        add_answer_rule(p)
        if not narrative and p.alignment==WD_ALIGN_PARAGRAPH.CENTER:
            p.alignment=WD_ALIGN_PARAGRAPH.LEFT
            p.paragraph_format.left_indent=Inches(0.75)
            p.paragraph_format.right_indent=Inches(0.3)
    if narrative:
        p.alignment=WD_ALIGN_PARAGRAPH.LEFT
        p.paragraph_format.left_indent=Inches(0.34)
        p.paragraph_format.right_indent=Inches(0.08)
        p.paragraph_format.line_spacing=Pt(18)
        p.paragraph_format.space_before=Pt(0)
        p.paragraph_format.space_after=Pt(0)
        ppr=p._p.get_or_add_pPr()
        snap=ppr.find(qn('w:snapToGrid'))
        if snap is None:
            snap=OxmlElement('w:snapToGrid'); snap.set(qn('w:val'),'0')
            spacing=ppr.find(qn('w:spacing'))
            ppr.insert(ppr.index(spacing) if spacing is not None else len(ppr),snap)
    return p

def find_para(paragraphs, starts):
    for p in paragraphs:
        if p.text.strip().startswith(starts): return p
    raise ValueError('Paragraph not found: '+starts)

def fill_first_placeholder_after(paragraphs, label, value, size=10.5):
    idx=next(i for i,p in enumerate(paragraphs) if p.text.strip().startswith(label))
    for p in paragraphs[idx+1:]:
        if '_' in p.text:
            return replace_placeholder(p,value,size)
        if p.text.strip() and not p.text.strip().startswith('('):
            break
    raise ValueError('Placeholder after label not found: '+label)

def fill_block_after(paragraphs,label,values,size=12.5,keep_blank_lines=None):
    idx=next(i for i,p in enumerate(paragraphs) if p.text.strip().startswith(label))
    slots=[]
    for p in paragraphs[idx+1:]:
        txt=p.text.strip()
        if txt and set(txt)=={'_'}:
            slots.append(p)
        elif slots and txt:
            break
    if len(slots)<len(values):
        raise ValueError(f'Not enough lines after {label}: {len(slots)} < {len(values)}')
    for p,value in zip(slots,values): replace_placeholder(p,value,size,narrative=True)
    if keep_blank_lines is not None:
        for p in slots[len(values)+keep_blank_lines:]:
            parent=p._element.getparent()
            if parent is not None:
                parent.remove(p._element)

# Fill the assignment form in a working copy; the supplied source remains unchanged.
doc=Document(str(ASSIGNMENT))
paras=doc.paragraphs
fill_first_placeholder_after(paras,'Дисциплина','Языки программирования',13)
fill_first_placeholder_after(paras,'Направление/Специальность','10.03.01 — Информационная безопасность',12.5)
fill_first_placeholder_after(paras,'Проект (тема)',topic,13)
replace_placeholder(find_para(paras,'1.1. Кафедра'),group,13,prefix_space=False)
# The student and project title are the following blank lines in section 1.1.
idx=next(i for i,p in enumerate(paras) if p.text.strip().startswith('1.1. Кафедра'))
slots=[]
for p in paras[idx+1:]:
    if '_' in p.text: slots.append(p)
    elif slots and p.text.strip().startswith('1.2.'): break
replace_placeholder(slots[0],student,13)
replace_placeholder(slots[1],topic,13)
fill_first_placeholder_after(paras,'2.1. Руководитель работы/проекта:',supervisor,12.5)
fill_block_after(paras,'2.2. Цель и задачи проекта:',[
 'Цель — создать Android-приложение «Онлайн-кинотеатр».',
 '1. Спроектировать экраны и переходы между ними.',
 '2. Реализовать вход, регистрацию и проверку полей.',
 '3. Создать каталог, поиск и карточку фильма.',
 '4. Получать данные о фильмах через REST API.',
 '5. Загружать постеры и воспроизводить видео.',
 '6. Обрабатывать ошибки сети и загрузки контента.'
],12.5,keep_blank_lines=1)
fill_block_after(paras,'2.3. Актуальность выполнения проекта:',[
 'Каталог, поиск и карточка фильма помогают быстро выбрать',
 'контент для просмотра в одном Android-приложении.',
 'Сведения поступают с сервера, а встроенный плеер позволяет',
 'перейти к просмотру без смены приложения.',
 'При разработке учитываются сбои сети, сервера и видео.',
 'Проект помогает применить Kotlin, Android и REST API.'
],12.2,keep_blank_lines=1)
fill_block_after(paras,'2.4. Предполагаемые пути получения научных/научно-технических результатов:',[
 'Спроектировать сценарии и структуру экранов приложения.',
 'Создать интерфейс на Kotlin и Jetpack Compose.',
 'Подключить REST API через Retrofit и обработку JSON.',
 'Использовать Coil и Media3 / ExoPlayer, проверить навигацию.'
],12.5)
fill_block_after(paras,'2.5. Планируемые научные/научно-технические результаты работ по проекту:',[
 'Приложение на Kotlin с экранами входа, регистрации,',
 'каталога, поиска, карточки фильма и видеоплеера.',
 'Каталог и сведения о фильмах загружаются через REST API.',
 'Постеры отображаются по URL, видео управляется в плеере.',
 'Предусмотрена обработка ошибок сети и загрузки контента.'
],12.5)
fill_block_after(paras,'2.6. Перечень объектов интеллектуальной собственности, которые используются при выполнении работы.',[
 'Используются Kotlin, Android SDK, Jetpack Compose, Retrofit,',
 'Coil, Media3 / ExoPlayer и Git.'
],12.2)

# Calendar stages are supplied as release-checkpoint placeholders; fill only planned outputs.
calendar=doc.tables[1]
for r,text in zip((1,2,3),(
 'Сценарии, требования и прототип основных экранов',
 'Каталог, поиск, REST API, экран фильма и постеры',
 'Видеоплеер, обработка ошибок, интеграция приложения'
)):
    cell=calendar.cell(r,2)
    p=cell.paragraphs[0]
    for extra in list(cell.paragraphs[1:]):
        extra._element.getparent().remove(extra._element)
    clear_runs(p)
    run=p.add_run(text); format_run(run,12)
    p.alignment=WD_ALIGN_PARAGRAPH.LEFT
# Match the sample's completed quantity columns: one planned program and zero
# for the remaining output categories.
for row in range(1,14):
    cell=doc.tables[2].cell(row,2)
    clear_runs(cell.paragraphs[0])
    value='1' if row==10 else '0'
    r=cell.paragraphs[0].add_run(value); format_run(r,12.5)
    cell.paragraphs[0].alignment=WD_ALIGN_PARAGRAPH.CENTER
for row in range(1,6):
    cell=doc.tables[3].cell(row,2)
    clear_runs(cell.paragraphs[0])
    r=cell.paragraphs[0].add_run('0'); format_run(r,12.5)
    cell.paragraphs[0].alignment=WD_ALIGN_PARAGRAPH.CENTER
# Keep the checkpoint table and information card on the same page breaks as the reference.
calendar.rows[2].cells[0].paragraphs[0].paragraph_format.page_break_before=True
for row in doc.tables[2].rows:
    row.height=Pt(28)
    row.height_rule=WD_ROW_HEIGHT_RULE.AT_LEAST
doc.tables[2].rows[8].cells[0].paragraphs[0].paragraph_format.page_break_before=True
for row in calendar.rows[1:]:
    row.height=Inches(0.9)
    row.height_rule=WD_ROW_HEIGHT_RULE.AT_LEAST
# Keep section headings with their content in the rendered form.
find_para(paras,'2.4. Предполагаемые пути').paragraph_format.keep_with_next=True
# Add the student's name to the signature's deciphering field; leave the signature blank.
signature_p=find_para(paras,'Студент (Исполнитель)')
signature_matches=list(re.finditer(r'_+',signature_p.text))
if len(signature_matches)>=2:
    full_text=signature_p.text
    second=signature_matches[1]
    prefix=full_text[:second.start()]
    suffix=full_text[second.end():]
    clear_runs(signature_p)
    base=signature_p.add_run(prefix)
    base.font.name='Times New Roman'; base.font.size=Pt(12)
    name_run=signature_p.add_run('Карандашов А.А.')
    format_run(name_run,12.5)
    trailing=signature_p.add_run(suffix)
    trailing.font.name='Times New Roman'; trailing.font.size=Pt(12)
# Marker will become a section break when the two forms are joined.
marker=doc.add_paragraph('__APP_START__')
marker.paragraph_format.space_before=Pt(0); marker.paragraph_format.space_after=Pt(0)
marker.paragraph_format.line_spacing=Pt(1)
marker_run=marker.runs[0]; marker_run.font.size=Pt(1); marker_run.font.color.rgb=RGBColor(255,255,255)
doc.save(str(OUT_ASSIGNMENT))

# Fill the application form; course, date and signatures stay blank because none were supplied.
app=Document(str(APPLICATION))
paras=app.paragraphs
p=find_para(paras,'группы')
replace_placeholder(p,group,10.8,prefix_space=True)
# The first blank name line follows the group line.
idx=next(i for i,p in enumerate(paras) if p.text.strip().startswith('группы'))
for p in paras[idx+1:]:
    if '_' in p.text:
        replace_placeholder(p,student,10.2)
        name_idx=paras.index(p)
        for extra in paras[name_idx+1:]:
            if '_' in extra.text:
                for run in extra.runs: run.text=run.text.replace('_','')
                break
        break
p=find_para(paras,'Прошу утвердить тему курсовой работы/проекта:')
idx=paras.index(p)
for candidate in paras[idx+1:]:
    if '_' in candidate.text:
        replace_placeholder(candidate,topic,10.8)
        break
else: raise ValueError('Topic line not found')
# Mark the direction specified in the supplied data; preserve the other option as printed.
p=find_para(paras,'10.03.01')
clear_runs(p)
r=p.add_run('\t✓ 10.03.01 — «Информационная безопасность»')
format_run(r,10.8)
p=find_para(paras,'и назначить руководителем')
idx=paras.index(p)
for candidate in paras[idx+1:]:
    if '_' in candidate.text:
        replace_placeholder(candidate,supervisor,10.0)
        break
else: raise ValueError('Supervisor line not found')
app.save(str(OUT_APPLICATION))
print(OUT_ASSIGNMENT)
print(OUT_APPLICATION)







