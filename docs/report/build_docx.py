"""Builds the Word version of the report from report.html (same text as the PDF).

Usage: python build_docx.py   (run charts.py first)
Output: <project>/Tatreez_Report.docx
"""
import html
import json
import re
from html.parser import HTMLParser
from pathlib import Path

from docx import Document
from docx.enum.section import WD_SECTION
from docx.enum.table import WD_TABLE_ALIGNMENT, WD_CELL_VERTICAL_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_BREAK
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Pt, Cm, RGBColor, Emu

HERE = Path(__file__).parent
ROOT = HERE.parent.parent
TPL = Path(r"C:\Users\hp\Desktop\sanoai\Assignment_Research_Methodology\template\img")
FONT = "Times New Roman"
NAVY = RGBColor(0x1F, 0x38, 0x64)
BODY = 11.5


# ---------------------------------------------------------------- tiny HTML tree
class Node:
    def __init__(self, tag, attrs=None, parent=None):
        self.tag, self.attrs, self.parent, self.kids = tag, dict(attrs or {}), parent, []

    def cls(self):
        return self.attrs.get("class", "").split()


class Tree(HTMLParser):
    VOID = {"br", "img", "meta"}

    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.root = Node("root")
        self.cur = self.root

    def handle_starttag(self, tag, attrs):
        n = Node(tag, attrs, self.cur)
        self.cur.kids.append(n)
        if tag not in self.VOID:
            self.cur = n

    def handle_endtag(self, tag):
        n = self.cur
        while n is not self.root and n.tag != tag:
            n = n.parent
        if n is not self.root:
            self.cur = n.parent

    def handle_data(self, data):
        self.cur.kids.append(data)


def text_of(n):
    if isinstance(n, str):
        return n
    return "".join(text_of(k) for k in n.kids)


def clean(s):
    return re.sub(r"\s+", " ", s.replace("\xa0", "\u00a0"))


# ---------------------------------------------------------------- docx helpers
doc = Document()
sec = doc.sections[0]
sec.page_width, sec.page_height = Cm(21), Cm(29.7)
sec.left_margin = sec.right_margin = Cm(2.2)
sec.top_margin, sec.bottom_margin = Cm(2.0), Cm(2.0)
TEXT_W = sec.page_width - sec.left_margin - sec.right_margin

st = doc.styles["Normal"]
st.font.name = FONT
st.font.size = Pt(BODY)
st.element.rPr.rFonts.set(qn("w:eastAsia"), FONT)
st.paragraph_format.space_after = Pt(5)
st.paragraph_format.line_spacing = 1.15
for name, size, before, after in [("Heading 1", 14, 14, 6), ("Heading 2", 12, 10, 4)]:
    h = doc.styles[name]
    h.font.name, h.font.size, h.font.bold, h.font.italic = FONT, Pt(size), True, name == "Heading 2"
    h.font.color.rgb = NAVY
    h.element.rPr.rFonts.set(qn("w:asciiTheme"), "") if False else None
    rf = h.element.rPr.rFonts
    for a in ("w:ascii", "w:hAnsi", "w:eastAsia", "w:cs"):
        rf.set(qn(a), FONT)
    for a in ("w:asciiTheme", "w:hAnsiTheme", "w:eastAsiaTheme", "w:cstheme"):
        if rf.get(qn(a)) is not None:
            del rf.attrib[qn(a)]
    h.paragraph_format.space_before, h.paragraph_format.space_after = Pt(before), Pt(after)
    h.paragraph_format.keep_with_next = True


def border_bottom(p, sz=6, color="1F3864", val="single"):
    pPr = p._p.get_or_add_pPr()
    b = OxmlElement("w:pBdr")
    e = OxmlElement("w:bottom")
    e.set(qn("w:val"), val); e.set(qn("w:sz"), str(sz)); e.set(qn("w:space"), "1"); e.set(qn("w:color"), color)
    b.append(e); pPr.append(b)


def shade(cell, fill):
    tcPr = cell._tc.get_or_add_tcPr()
    s = OxmlElement("w:shd")
    s.set(qn("w:val"), "clear"); s.set(qn("w:color"), "auto"); s.set(qn("w:fill"), fill)
    tcPr.append(s)


def cell_margins(table, top=40, bottom=40, left=80, right=80):
    tblPr = table._tbl.tblPr
    m = OxmlElement("w:tblCellMar")
    for k, v in (("top", top), ("left", left), ("bottom", bottom), ("right", right)):
        e = OxmlElement(f"w:{k}"); e.set(qn("w:w"), str(v)); e.set(qn("w:type"), "dxa"); m.append(e)
    tblPr.append(m)


def no_split(row):
    trPr = row._tr.get_or_add_trPr()
    e = OxmlElement("w:cantSplit"); trPr.append(e)


def header_row(row):
    trPr = row._tr.get_or_add_trPr()
    e = OxmlElement("w:tblHeader"); trPr.append(e)


def table_borders(table, color="808080", sz=4, inside=True):
    tblPr = table._tbl.tblPr
    b = OxmlElement("w:tblBorders")
    for k in ("top", "left", "bottom", "right") + (("insideH", "insideV") if inside else ()):
        e = OxmlElement(f"w:{k}")
        e.set(qn("w:val"), "single"); e.set(qn("w:sz"), str(sz)); e.set(qn("w:color"), color)
        b.append(e)
    tblPr.append(b)


def field(run, instr):
    for t, v in (("begin", None), (None, instr), ("end", None)):
        if t:
            e = OxmlElement("w:fldChar"); e.set(qn("w:fldCharType"), t); run._r.append(e)
        else:
            e = OxmlElement("w:instrText"); e.set(qn("xml:space"), "preserve"); e.text = v; run._r.append(e)


def add_link(p, url, text, size=None):
    rid = p.part.relate_to(url, "http://schemas.openxmlformats.org/officeDocument/2006/relationships/hyperlink", is_external=True)
    h = OxmlElement("w:hyperlink"); h.set(qn("r:id"), rid)
    r = OxmlElement("w:r"); rPr = OxmlElement("w:rPr")
    c = OxmlElement("w:color"); c.set(qn("w:val"), "0563C1"); rPr.append(c)
    u = OxmlElement("w:u"); u.set(qn("w:val"), "single"); rPr.append(u)
    f = OxmlElement("w:rFonts"); f.set(qn("w:ascii"), FONT); f.set(qn("w:hAnsi"), FONT); rPr.append(f)
    if size:
        s = OxmlElement("w:sz"); s.set(qn("w:val"), str(int(size * 2))); rPr.append(s)
    r.append(rPr)
    t = OxmlElement("w:t"); t.text = text; t.set(qn("xml:space"), "preserve"); r.append(t)
    h.append(r); p._p.append(h)


def inline(p, node, fmt=None, size=None, color=None):
    """Writes the inline content of node into paragraph p."""
    fmt = fmt or {}
    for k in node.kids:
        if isinstance(k, str):
            t = clean(k)
            if not t:
                continue
            r = p.add_run(t)
            r.bold = fmt.get("b"); r.italic = fmt.get("i")
            if fmt.get("code"):
                r.font.name = "Consolas"; r.font.size = Pt((size or BODY) - 1.5)
            elif size:
                r.font.size = Pt(size)
            if fmt.get("sub"):
                r.font.subscript = True
            if color:
                r.font.color.rgb = color
        elif k.tag in ("b", "strong"):
            inline(p, k, {**fmt, "b": True}, size, color)
        elif k.tag in ("i", "em"):
            inline(p, k, {**fmt, "i": True}, size, color)
        elif k.tag == "code":
            inline(p, k, {**fmt, "code": True}, size, color)
        elif k.tag == "sub":
            inline(p, k, {**fmt, "sub": True}, size, color)
        elif k.tag == "a":
            add_link(p, k.attrs["href"], clean(text_of(k)), size)
        elif k.tag == "br":
            p.add_run().add_break()
        elif k.tag in ("ol", "ul"):
            continue   # nested lists are written by the list writer
        else:
            inline(p, k, fmt, size, color)


def para(node, style=None, align=WD_ALIGN_PARAGRAPH.JUSTIFY, size=None):
    p = doc.add_paragraph(style=style)
    p.alignment = align
    inline(p, node, size=size)
    return p


def strip_lead(p):
    # remove leading space in the first run
    if p.runs and p.runs[0].text.startswith(" "):
        p.runs[0].text = p.runs[0].text.lstrip()


def write_list(node, level=0):
    ordered = node.tag == "ol"
    refs = "refs" in node.cls()
    i = 0
    for li in node.kids:
        if isinstance(li, str) or li.tag != "li":
            continue
        i += 1
        p = doc.add_paragraph()
        pf = p.paragraph_format
        indent = Cm(0.9 + 0.7 * level)
        pf.left_indent, pf.first_line_indent = indent, -Cm(0.6 if not refs else 0.8)
        pf.space_after = Pt(3)
        p.alignment = WD_ALIGN_PARAGRAPH.JUSTIFY if not refs else WD_ALIGN_PARAGRAPH.LEFT
        mark = f"[{i}]" if refs else (f"{i}." if ordered else "•")
        r = p.add_run(mark + "\t")
        pf.tab_stops.add_tab_stop(indent)
        inline(p, li, size=10.5 if refs else None)
        if len(p.runs) > 1 and p.runs[1].text.startswith(" "):
            p.runs[1].text = p.runs[1].text.lstrip()
        for sub in li.kids:
            if not isinstance(sub, str) and sub.tag in ("ol", "ul"):
                write_list(sub, level + 1)


def caption(text, above):
    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.LEFT
    p.paragraph_format.space_before = Pt(6 if above else 2)
    p.paragraph_format.space_after = Pt(3 if above else 9)
    p.paragraph_format.keep_with_next = above
    m = re.match(r"(Table \d+\.|Figure \d+\.)(.*)", text)
    if m:
        r = p.add_run(m.group(1)); r.bold = True; r.font.size = Pt(10)
        r = p.add_run(m.group(2)); r.font.size = Pt(10)
    else:
        r = p.add_run(text); r.font.size = Pt(10)
    return p


def picture(path, width):
    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.keep_with_next = True
    p.paragraph_format.space_after = Pt(2)
    p.add_run().add_picture(str(path), width=width)


def write_table(node):
    cap = next((k for k in node.kids if not isinstance(k, str) and k.tag == "caption"), None)
    rows = [k for k in node.kids if not isinstance(k, str) and k.tag == "tr"]
    rq = "rq" in node.cls()
    small = "small" in node.cls()
    size = 10.5 if rq else (9.5 if small else 10)
    if cap is not None:
        caption(clean(text_of(cap)).strip(), True)
    # grid size with spans
    grid = []
    spans = {}
    ncols = 0
    for ri, tr in enumerate(rows):
        cells = [c for c in tr.kids if not isinstance(c, str) and c.tag in ("td", "th")]
        col = 0
        line = []
        for c in cells:
            while (ri, col) in spans:
                col += 1
            rs, cs = int(c.attrs.get("rowspan", 1)), int(c.attrs.get("colspan", 1))
            line.append((col, rs, cs, c))
            for r in range(rs):
                for cc in range(cs):
                    if r or cc:
                        spans[(ri + r, col + cc)] = True
            col += cs
        ncols = max(ncols, col)
        grid.append(line)
    t = doc.add_table(rows=len(rows), cols=ncols)
    t.alignment = WD_TABLE_ALIGNMENT.CENTER
    if rq:
        t.autofit = True
    else:
        table_borders(t, "8C8C8C", 4)
    cell_margins(t, 30, 30, 70, 70)
    for ri, line in enumerate(grid):
        tr_node = rows[ri]
        no_split(t.rows[ri])
        is_head = all(c.tag == "th" for _, _, _, c in line) and line
        if is_head:
            header_row(t.rows[ri])
        for col, rs, cs, c in line:
            cell = t.cell(ri, col)
            if rs > 1 or cs > 1:
                cell = cell.merge(t.cell(ri + rs - 1, col + cs - 1))
            cell.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.CENTER
            p = cell.paragraphs[0]
            p.paragraph_format.space_after = Pt(0)
            p.paragraph_format.line_spacing = 1.0
            p.paragraph_format.keep_with_next = ri < len(rows) - 1
            p.alignment = WD_ALIGN_PARAGRAPH.LEFT
            if small or "raw" in node.cls():
                p.alignment = WD_ALIGN_PARAGRAPH.CENTER
            col_color = None
            if "ok" in c.cls():
                col_color = RGBColor(0x3C, 0x5A, 0x14)
            if "no" in c.cls():
                col_color = RGBColor(0xA6, 0x1E, 0x2B)
            if c.tag == "th":
                shade(cell, "1F3864")
                inline(p, c, {"b": True}, size, RGBColor(0xFF, 0xFF, 0xFF))
            else:
                inline(p, c, {"b": True} if (rq and col == 0) or col_color else {}, size, col_color)
                if "hl" in tr_node.cls():
                    shade(cell, "F6ECEC")
            strip_lead(p)
    if rq:
        # no borders for the question lists, first column narrow
        for row in t.rows:
            row.cells[0].width = Cm(1.3)
            row.cells[1].width = TEXT_W - Cm(1.3)
    else:
        fit_widths(t, TEXT_W if not small else int(TEXT_W * 0.92))
    doc.add_paragraph().paragraph_format.space_after = Pt(2)


def raw_table():
    rows = json.load(open(HERE / "fig" / "stats.json"))
    task = {"COUNT": "Counting", "SHA256": "SHA-256"}
    strat = {"SEQUENTIAL": "Sequential", "THREAD_PER_FILE": "Per file", "POOL": "Pool"}
    caption("Table 7. Execution time (s) of every run, in the order they ran.", True)
    head = ["Part", "Work", "Strategy", "Thr."] + [str(i) for i in range(1, 11)] + ["Avg", "CV"]
    t = doc.add_table(rows=len(rows) + 1, cols=len(head))
    t.alignment = WD_TABLE_ALIGNMENT.CENTER
    table_borders(t, "A6A6A6", 2)
    cell_margins(t, 10, 10, 30, 30)
    header_row(t.rows[0])
    data = [head] + [[r["part"], task[r["task"]], strat[r["strategy"]], str(r["threads"])]
                     + [f"{x:.3f}" for x in r["runs"]] + [f"{r['mean']:.3f}", f"{r['cv']:.1f}%"] for r in rows]
    for ri, line in enumerate(data):
        no_split(t.rows[ri])
        for ci, v in enumerate(line):
            cell = t.cell(ri, ci)
            p = cell.paragraphs[0]
            p.paragraph_format.space_after = Pt(0); p.paragraph_format.line_spacing = 1.0
            p.alignment = WD_ALIGN_PARAGRAPH.CENTER
            r = p.add_run(v); r.font.size = Pt(7.5)
            if ri == 0:
                shade(cell, "1F3864"); r.bold = True; r.font.color.rgb = RGBColor(0xFF, 0xFF, 0xFF)
            elif ci == 14:
                r.bold = True
    fit_widths(t)


def fit_widths(t, total=None, minw=1.0):
    """Sets column widths in proportion to the longest text in each column."""
    total = total or TEXT_W
    n = len(t.columns)
    lens = [0] * n
    for row in t.rows:
        seen = set()
        for ci, cell in enumerate(row.cells):
            if id(cell._tc) in seen:
                continue
            seen.add(id(cell._tc))
            words = cell.text.split()
            longest = max((len(w) for w in words), default=1)
            lens[ci] = max(lens[ci], min(len(cell.text), 34), longest + 1)
    lens = [max(l, minw * 4) for l in lens]
    longest = [1] * n
    for row in t.rows:
        for ci, cell in enumerate(row.cells):
            longest[ci] = max(longest[ci], max((len(w) for w in cell.text.split()), default=1))
    mins = [int(Cm(0.2) * (lw + 1.5)) for lw in longest]
    rest = max(0, int(total) - sum(mins))
    extra = [max(0, l - lw) for l, lw in zip(lens, longest)]
    te = sum(extra) or 1
    ws = [m + int(rest * e / te) for m, e in zip(mins, extra)]
    if sum(ws) > total:
        ws = [int(w * total / sum(ws)) for w in ws]
    tbl = t._tbl
    grid = tbl.tblGrid
    for gc, w in zip(grid.findall(qn("w:gridCol")), ws):
        gc.set(qn("w:w"), str(int(w / 635)))
    for row in t.rows:
        for ci, cell in enumerate(row.cells):
            cell.width = ws[ci]
    tblPr = tbl.tblPr
    lay = OxmlElement("w:tblLayout"); lay.set(qn("w:type"), "fixed"); tblPr.append(lay)


# ---------------------------------------------------------------- page furniture
def letterhead():
    t = doc.add_table(rows=1, cols=3)
    t.alignment = WD_TABLE_ALIGNMENT.CENTER
    widths = [Cm(3.6), TEXT_W - Cm(7.2), Cm(3.6)]
    for i, w in enumerate(widths):
        t.rows[0].cells[i].width = w
        t.rows[0].cells[i].vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.CENTER
    c0 = t.rows[0].cells[0].paragraphs[0]; c0.alignment = WD_ALIGN_PARAGRAPH.CENTER
    c0.add_run().add_picture(str(HERE / "brand" / "aqsa_logo.png"), width=Cm(2.6))
    c2 = t.rows[0].cells[2].paragraphs[0]; c2.alignment = WD_ALIGN_PARAGRAPH.CENTER
    c2.add_run().add_picture(str(HERE / "brand" / "faculty_logo.png"), width=Cm(2.4))
    mid = t.rows[0].cells[1]
    lines = [("Al-Aqsa University", 13, True), ("Faculty of Computers and Information Technology", 12, False),
             ("M.Sc. Cyber-Physical Systems", 11, False), ("Advanced Cloud Computing and Distributed Systems", 11, True)]
    for i, (txt, sz, b) in enumerate(lines):
        p = mid.paragraphs[0] if i == 0 else mid.add_paragraph()
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
        p.paragraph_format.space_after = Pt(1)
        r = p.add_run(txt); r.font.size = Pt(sz); r.bold = b
        r.font.color.rgb = NAVY if b else RGBColor(0x26, 0x26, 0x26)
    rule = doc.add_paragraph(); rule.paragraph_format.space_after = Pt(10)
    border_bottom(rule, 18, "1F3864", "thickThinSmallGap")


def info_table():
    rows = [("Student Name", "Basmalah Tareq Qaseem", "Student ID", "2620260861"),
            ("Instructor", "Dr. Mohammed Abdullatif Radi", "Assignment", "2.1 (Multithreading)"),
            ("Source code", "https://github.com/basmalah-Tarq/Tatreez", "Date", "December 2026")]
    t = doc.add_table(rows=len(rows), cols=4)
    t.alignment = WD_TABLE_ALIGNMENT.CENTER
    table_borders(t, "BFBFBF", 4)
    cell_margins(t, 40, 40, 90, 90)
    ws = [Cm(2.9), Cm(6.6), Cm(2.6), TEXT_W - Cm(12.1)]
    for ri, row in enumerate(rows):
        for ci, v in enumerate(row):
            cell = t.cell(ri, ci); cell.width = ws[ci]
            p = cell.paragraphs[0]; p.paragraph_format.space_after = Pt(0)
            if ci % 2 == 0:
                shade(cell, "EAF0F8"); r = p.add_run(v); r.bold = True; r.font.size = Pt(10.5)
            elif v.startswith("https://"):
                add_link(p, v, v, 10.5)
            else:
                r = p.add_run(v); r.font.size = Pt(10.5)
    doc.add_paragraph().paragraph_format.space_after = Pt(4)


def footer():
    p = sec.footer.paragraphs[0]
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    for txt, instr in (("Page ", None), (None, "PAGE"), (" of ", None), (None, "NUMPAGES")):
        r = p.add_run(txt or "")
        r.font.size = Pt(9); r.font.color.rgb = RGBColor(0x59, 0x59, 0x59)
        if instr:
            field(r, instr)


# ---------------------------------------------------------------- walk the report
src = (HERE / "report.html").read_text(encoding="utf8")
tree = Tree(); tree.feed(src)

letterhead()
footer()


def walk(n):
    for k in n.kids:
        if isinstance(k, str):
            continue
        c = k.cls()
        if k.tag == "header":
            h1 = next(x for x in k.kids if not isinstance(x, str) and x.tag == "h1")
            p = doc.add_paragraph(); p.alignment = WD_ALIGN_PARAGRAPH.CENTER
            p.paragraph_format.space_after = Pt(10)
            r = p.add_run(clean(text_of(h1)).strip()); r.bold = True; r.font.size = Pt(17); r.font.color.rgb = NAVY
            info_table()
        elif k.tag == "div" and "abstract" in c:
            for x in k.kids:
                if isinstance(x, str) or x.tag != "p":
                    continue
                p = para(x, size=10.5)
                p.paragraph_format.left_indent = p.paragraph_format.right_indent = Cm(0.6)
                p.paragraph_format.space_after = Pt(4)
            rule = doc.add_paragraph(); rule.paragraph_format.space_after = Pt(6)
            border_bottom(rule, 6, "808080")
        elif k.tag == "div":
            walk(k)
        elif k.tag == "h2":
            t = clean(text_of(k)).strip()
            p = doc.add_paragraph(t, style="Heading 1")
            if t.startswith("Appendix A"):
                p.paragraph_format.page_break_before = True
            if t.startswith("Appendix C"):
                p.paragraph_format.page_break_before = True
        elif k.tag == "h3":
            doc.add_paragraph(clean(text_of(k)).strip(), style="Heading 2")
        elif k.tag == "p":
            raw = text_of(k).strip()
            if raw == "{{RAW}}":
                raw_table(); continue
            p = para(k); strip_lead(p)
        elif k.tag in ("ul", "ol"):
            write_list(k)
        elif k.tag == "table":
            write_table(k)
        elif k.tag == "figure":
            body = text_of(k)
            cap = next((x for x in k.kids if not isinstance(x, str) and x.tag == "figcaption"), None)
            m = re.search(r"\{\{(SVG|IMG):(\w+)\}\}", body)
            if m:
                kind, name = m.groups()
                if kind == "SVG":
                    picture(HERE / "fig" / f"{name}.png", Cm(14.5))
                else:
                    path = HERE / f"{name}.png"
                    if not path.exists():
                        path = ROOT / "docs" / f"{name}.png"
                    picture(path, TEXT_W)
            if cap is not None:
                caption(clean(text_of(cap)).strip(), False)
        else:
            # text placeholders such as {{RAW}} sit directly in the div
            pass
        # bare {{RAW}} text inside appendix div
    for k in n.kids:
        if isinstance(k, str) and "{{RAW}}" in k:
            raw_table()


walk(tree.root)
out = ROOT / "Tatreez_Report.docx"
doc.core_properties.title = "Performance Analysis of Multithreaded Log File Processing: I/O-bound and CPU-bound Work on a Four-Core Laptop"
doc.core_properties.author = "Basmalah Tareq Qaseem"
doc.save(out)
print(out)
