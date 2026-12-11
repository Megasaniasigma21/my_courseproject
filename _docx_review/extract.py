from docx import Document
from docx.text.paragraph import Paragraph
from docx.table import Table
from zipfile import ZipFile
from pathlib import Path

paths = [
 r'C:\Users\Пользователь\Downloads\Telegram Desktop\Zadanie_k_kursovoy_rabote.docx',
 r'C:\Users\Пользователь\Downloads\Telegram Desktop\Заявление на курсовую работу.docx',
 r'C:\Users\Пользователь\Downloads\Дизайн документ.docx',
]

def walk(container):
    for child in container.element.body.iterchildren():
        if child.tag.endswith('}p'):
            yield Paragraph(child, container)
        elif child.tag.endswith('}tbl'):
            yield Table(child, container)

for path in paths:
    print('\n' + '='*100 + '\nFILE: ' + path)
    doc=Document(path)
    for i,s in enumerate(doc.sections):
        print(f'SECTION {i}: size={s.page_width/914400:.2f}x{s.page_height/914400:.2f}in margins={s.top_margin/914400:.2f},{s.right_margin/914400:.2f},{s.bottom_margin/914400:.2f},{s.left_margin/914400:.2f}in orientation={s.orientation}')
    for n,item in enumerate(walk(doc)):
        if isinstance(item, Paragraph):
            txt=item.text.replace('\t','\\t').replace('\n','\\n')
            r=[]
            for run in item.runs:
                if run.text.strip():
                    r.append((run.text[:70],run.font.name,run.font.size.pt if run.font.size else None,run.bold,run.italic,run.underline))
            print(f'P{n} [{item.style.name}] align={item.alignment}: {txt!r} RUNS={r}')
        else:
            print(f'TABLE {n} {len(item.rows)}x{len(item.columns)}')
            for ri,row in enumerate(item.rows):
                print('  ROW',ri, [c.text.replace('\n',' / ') for c in row.cells])
                for ci,c in enumerate(row.cells):
                    for pi,p in enumerate(c.paragraphs):
                        if p.text or p.runs:
                            rr=[(run.text[:80],run.font.name,run.font.size.pt if run.font.size else None,run.bold,run.italic,run.underline) for run in p.runs]
                            print(f'    CELL[{ri},{ci}] P{pi} style={p.style.name} text={p.text!r} runs={rr}')
    for kind in ['header','footer']:
        for si,s in enumerate(doc.sections):
            obj=getattr(s,kind)
            vals=[p.text for p in obj.paragraphs if p.text.strip()]
            if vals: print(kind.upper(),si,vals)
    with ZipFile(path) as z:
        names=z.namelist()
        rels=[n for n in names if n.endswith('.rels')]
        media=[n for n in names if n.startswith('word/media/')]
        print('PACKAGE parts=',len(names),'media=',media,'rels=',rels)
        print('OTHER=',[n for n in names if any(x in n for x in ['comments','footnotes','endnotes','customXml','embeddings'])])

