"""Сборка Word-черновика из report.md без сторонних зависимостей."""
from pathlib import Path
import re
from xml.sax.saxutils import escape
from zipfile import ZipFile, ZIP_DEFLATED

ROOT = Path(__file__).resolve().parent
OUTPUT = ROOT / 'СтрельцоваС326_ПР4_МДК03.02_черновик.docx'
W = 'http://schemas.openxmlformats.org/wordprocessingml/2006/main'


def paragraph(text, style=None):
    props = '<w:pPr><w:pStyle w:val="%s"/></w:pPr>' % style if style else ''
    return '<w:p>%s<w:r><w:t xml:space="preserve">%s</w:t></w:r></w:p>' % (props, escape(text))


def table(rows):
    result = ['<w:tbl><w:tblPr><w:tblW w:w="0" w:type="auto"/>',
              '<w:tblBorders>' + ''.join('<w:%s w:val="single" w:sz="4"/>' % side
                                        for side in ('top', 'left', 'bottom', 'right', 'insideH', 'insideV')),
              '</w:tblBorders></w:tblPr>']
    for index, row in enumerate(rows):
        props = '<w:trPr><w:cantSplit/>' + ('<w:tblHeader/>' if index == 0 else '') + '</w:trPr>'
        result.append('<w:tr>' + props + ''.join('<w:tc><w:tcPr><w:vAlign w:val="top"/></w:tcPr>' + paragraph(cell) + '</w:tc>' for cell in row) + '</w:tr>')
    result.append('</w:tbl>')
    return ''.join(result)


def build():
    lines = (ROOT / 'report.md').read_text(encoding='utf-8').splitlines()
    body, rows = [], []
    for line in lines + ['']:
        if line.startswith('|'):
            cells = [cell.strip() for cell in line.strip('|').split('|')]
            if not all(re.fullmatch(r':?-+:?', cell) for cell in cells):
                rows.append(cells)
            continue
        if rows:
            body.append(table(rows))
            rows = []
        if not line:
            continue
        heading = re.match(r'^(#{1,3}) (.*)', line)
        if heading:
            title = heading.group(2)
            if title in ('Содержание', '1 Сведения о работе и цель'):
                body.append('<w:p><w:r><w:br w:type="page"/></w:r></w:p>')
            body.append(paragraph(title, 'Heading' + str(len(heading.group(1)))))
        else:
            body.append(paragraph(line.replace('**', '').replace('`', '')))
    body.append('<w:sectPr><w:footerReference w:type="default" r:id="rIdFooter"/><w:titlePg/><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1134" w:right="850" w:bottom="1134" w:left="1701" w:footer="567"/></w:sectPr>')
    document = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?><w:document xmlns:w="%s" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><w:body>%s</w:body></w:document>' % (W, ''.join(body))
    styles = '<w:styles xmlns:w="%s"><w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii="Times New Roman" w:hAnsi="Times New Roman"/><w:sz w:val="28"/></w:rPr></w:rPrDefault><w:pPrDefault><w:pPr><w:spacing w:after="120" w:line="360" w:lineRule="auto"/></w:pPr></w:pPrDefault></w:docDefaults>' % W
    for level in range(1, 4):
        styles += '<w:style w:type="paragraph" w:styleId="Heading%d"><w:name w:val="heading %d"/><w:pPr><w:keepNext/><w:outlineLvl w:val="%d"/></w:pPr><w:rPr><w:b/></w:rPr></w:style>' % (level, level, level - 1)
    styles += '</w:styles>'
    types = '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/><Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/></Types>'
    rels = '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>'
    docrels = '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>'
    types = types.replace('</Types>', '<Override PartName="/word/footer1.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml"/></Types>')
    docrels = docrels.replace('</Relationships>', '<Relationship Id="rIdFooter" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/footer" Target="footer1.xml"/></Relationships>')
    footer = '<w:ftr xmlns:w="%s"><w:p><w:pPr><w:jc w:val="center"/></w:pPr><w:fldSimple w:instr="PAGE"><w:r><w:t>1</w:t></w:r></w:fldSimple></w:p></w:ftr>' % W
    with ZipFile(OUTPUT, 'w', ZIP_DEFLATED) as archive:
        for name, content in {'[Content_Types].xml': types, '_rels/.rels': rels, 'word/document.xml': document, 'word/styles.xml': styles, 'word/footer1.xml': footer, 'word/_rels/document.xml.rels': docrels}.items():
            archive.writestr(name, content)
    print(OUTPUT.name)


if __name__ == '__main__':
    build()
