import sys
sys.stdout.reconfigure(encoding='utf-8')
from docx import Document
from docx.text.paragraph import Paragraph
from docx.table import Table
from zipfile import ZipFile
paths=[r'C:\Users\Пользователь\Downloads\Telegram Desktop\Zadanie_k_kursovoy_rabote.docx',r'C:\Users\Пользователь\Downloads\Telegram Desktop\Заявление на курсовую работу.docx',r'C:\Users\Пользователь\Downloads\Дизайн документ.docx']
def walk(container):
 for child in container.element.body.iterchildren():
  if child.tag.endswith('}p'): yield Paragraph(child,container)
  elif child.tag.endswith('}tbl'): yield Table(child,container)
for path in paths:
 d=Document(path); print('\n=== '+path+' ===')
 for ix,s in enumerate(d.sections): print('SECTION',ix,'page',round(s.page_width/914400,2),round(s.page_height/914400,2),'margins',*[round(x/914400,2) for x in [s.top_margin,s.right_margin,s.bottom_margin,s.left_margin]])
 for n,item in enumerate(walk(d)):
  if isinstance(item,Paragraph):
   if item.text.strip(): print(f'P{n}: {item.text}')
  else:
   for ri,row in enumerate(item.rows): print(f'T{n}R{ri}: '+' | '.join(c.text.replace('\n',' / ') for c in row.cells))
 with ZipFile(path) as z:
  names=z.namelist()
  print('PACKAGE:',len(names),'parts; MEDIA:',[x for x in names if x.startswith('word/media/')],'SPECIAL:',[x for x in names if any(k in x for k in ['comments','footnotes','endnotes','customXml','embeddings'])])
