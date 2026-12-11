import sys
sys.stdout.reconfigure(encoding='utf-8')
from docx import Document
from pathlib import Path
p=Path(r'C:\My_corseproject\Курсовая_документы_заполненные.docx')
d=Document(str(p))
print('SECTIONS',len(d.sections))
for i,s in enumerate(d.sections):print('SECTION',i,'margins',*[round(x/914400,2) for x in [s.top_margin,s.right_margin,s.bottom_margin,s.left_margin]])
print('PARAGRAPHS')
for i,x in enumerate(d.paragraphs):
 if x.text.strip():
  fonts=sorted({r.font.name for r in x.runs if r.text.strip()})
  print(i,repr(x.text),fonts)
print('TABLES',len(d.tables))
for ti,t in enumerate(d.tables):
 print('TABLE',ti,len(t.rows),'x',len(t.columns))
 for ri,row in enumerate(t.rows):
  txt=[c.text.strip().replace('\n',' / ') for c in row.cells]
  if any(txt):print(' ',ri,txt)
