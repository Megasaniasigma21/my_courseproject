from zipfile import ZipFile, ZIP_DEFLATED
from pathlib import Path
from lxml import etree
import copy, os
out=Path(r'C:\My_corseproject\Курсовая_документы_заполненные.docx')
sources=[Path(r'C:\Users\Пользователь\Downloads\Telegram Desktop\Zadanie_k_kursovoy_rabote.docx'),Path(r'C:\Users\Пользователь\Downloads\Telegram Desktop\Заявление на курсовую работу.docx')]
W='http://schemas.openxmlformats.org/wordprocessingml/2006/main'
NS={'w':W}
TAG=lambda name: '{'+W+'}'+name

def get_sect(path):
 with ZipFile(path) as z:
  root=etree.fromstring(z.read('word/document.xml'))
 body=root.find('w:body',NS)
 return copy.deepcopy(body.find('w:sectPr',NS))
sect1=get_sect(sources[0]); sect2=get_sect(sources[1])
with ZipFile(out) as zin:
 files=[(info, zin.read(info.filename)) for info in zin.infolist()]
root=etree.fromstring(dict((i.filename,b) for i,b in files)['word/document.xml'])
body=root.find('w:body',NS)
marker=None
for p in body.findall('w:p',NS):
 text=''.join(p.xpath('.//w:t/text()',namespaces=NS))
 if text=='__APP_START__': marker=p; break
if marker is None: raise RuntimeError('Section boundary marker not found')
# Clear the temporary marker but retain its paragraph as a section break.
for child in list(marker):
 if child.tag!=TAG('pPr'): marker.remove(child)
ppr=marker.find('w:pPr',NS)
if ppr is None:
 ppr=etree.Element(TAG('pPr')); marker.insert(0,ppr)
for old in ppr.findall('w:sectPr',NS): ppr.remove(old)
if sect1.find('w:type',NS) is None:
 typ=etree.Element(TAG('type')); typ.set(TAG('val'),'nextPage'); sect1.insert(0,typ)
else:
 sect1.find('w:type',NS).set(TAG('val'),'nextPage')
ppr.append(sect1)
# The final section uses the application form's original page margins.
for old in body.findall('w:sectPr',NS): body.remove(old)
body.append(sect2)
xml=etree.tostring(root,xml_declaration=True,encoding='UTF-8',standalone=True)
tmp=out.with_suffix('.patched.docx')
with ZipFile(tmp,'w',ZIP_DEFLATED) as zout:
 for info,data in files:
  zout.writestr(info, xml if info.filename=='word/document.xml' else data)
os.replace(tmp,out)
print(out)
