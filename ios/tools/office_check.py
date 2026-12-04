import sys, docx, openpyxl, pptx, zipfile
d = sys.argv[1]
for f in ['t.docx', 't.xlsx', 't.pptx']:
    assert zipfile.ZipFile(f"{d}/{f}").testzip() is None, f
print([p.text for p in docx.Document(f"{d}/t.docx").paragraphs])
w = openpyxl.load_workbook(f"{d}/t.xlsx"); print(w.sheetnames, [[c.value for c in r] for r in w['Hal 1'].rows])
p = pptx.Presentation(f"{d}/t.pptx"); print(len(p.slides), p.slide_width, p.slide_height)
assert len(p.slides) == 2
print("OFFICE OK")
