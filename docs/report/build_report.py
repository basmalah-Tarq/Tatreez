"""Builds the English research report: report.html + figures -> report_print.html -> Tatreez_Report.pdf.

Usage: python build_report.py   (run charts.py first)
"""
import base64
import io
import json
import re
import subprocess
from pathlib import Path

from PIL import Image

HERE = Path(__file__).parent
ROOT = HERE.parent.parent
EDGE = r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe"

CSS = """
@page{size:A4;margin:20mm 19mm 20mm 19mm;@bottom-center{content:counter(page);font-family:'Times New Roman';font-size:10pt;color:#444}}
*{box-sizing:border-box;-webkit-print-color-adjust:exact;print-color-adjust:exact}
body{font-family:'Times New Roman',Times,serif;font-size:11pt;line-height:1.38;color:#111;margin:0;text-align:justify;hyphens:auto}
@media screen{body{width:172mm;margin:10mm auto}}
.title{text-align:center;margin-bottom:5mm}
.title h1{font-size:18pt;line-height:1.2;margin:0 0 4mm;font-weight:bold}
.author{font-size:12pt;margin:0 0 1mm}.affil{font-size:10pt;font-style:italic;margin:0;color:#333}
.abstract{border-top:1.2px solid #111;border-bottom:1.2px solid #111;padding:2.5mm 0;margin:0 0 4mm;font-size:10pt}
.abstract p{margin:0 0 1.5mm}.kw{margin:0}
h2{font-size:12.5pt;margin:6mm 0 2mm;break-after:avoid;color:#7c1420}
h3{font-size:11pt;margin:4mm 0 1.5mm;font-style:italic;break-after:avoid}
p{margin:0 0 2mm}
ol,ul{margin:0 0 2mm;padding-left:7mm}.tight li{margin:0 0 1mm}
code{font-family:Consolas,monospace;font-size:9.3pt}
table{border-collapse:collapse;margin:2mm auto 3.5mm;break-inside:avoid;font-size:9.5pt;text-align:left}
table.rq{width:100%;font-size:10.5pt}table.rq td{padding:0.8mm 2mm;vertical-align:top}table.rq td:first-child{font-weight:bold;width:11mm}
table.data{border-top:1.4px solid #111;border-bottom:1.4px solid #111}
table.data th{border-bottom:0.8px solid #111;padding:1mm 2mm;font-weight:bold;text-align:left}
table.data td{padding:0.7mm 2mm;border-top:0.4px solid #ddd}
table.data caption{caption-side:top;font-size:9.5pt;text-align:left;padding-bottom:1.2mm}
table.small{font-size:9pt}table.small td,table.small th{padding:0.6mm 1.8mm;text-align:center}
tr.hl td{background:#f6ecec}
td.ok{color:#3c5a14;font-weight:bold}td.no{color:#a61e2b;font-weight:bold}
figure{margin:2mm 0 4mm;text-align:center;break-inside:avoid}
figure svg{width:100%;height:auto;max-height:78mm}
figcaption{font-size:9.5pt;text-align:left;margin-top:1mm}
figure.shot img{width:100%;border:0.6px solid #999}
.appendix figure.shot{margin-bottom:5mm}
.refs{font-size:9.8pt;padding-left:7mm}.refs li{margin-bottom:1mm}
table.raw{font-size:8pt}table.raw td,table.raw th{padding:0.45mm 1.4mm;text-align:right}
table.raw td:nth-child(-n+3),table.raw th:nth-child(-n+3){text-align:left}
"""


def svg(name):
    s = (HERE / "fig" / f"{name}.svg").read_text(encoding="utf8")
    s = re.sub(r"<\?xml[^>]*>", "", s)
    s = re.sub(r"<!DOCTYPE[^>]*>", "", s)
    return re.sub(r'(<svg[^>]*?) width="[^"]*" height="[^"]*"', r"\1", s, count=1)


def img(name):
    p = HERE / f"{name}.png"
    if not p.exists():
        p = ROOT / "docs" / f"{name}.png"
    im = Image.open(p).convert("RGB")
    buf = io.BytesIO()
    im.save(buf, "JPEG", quality=82)
    return f'<img src="data:image/jpeg;base64,{base64.b64encode(buf.getvalue()).decode()}">'


def raw_table():
    rows = json.load(open(HERE / "fig" / "stats.json"))
    task = {"COUNT": "Counting", "SHA256": "SHA-256"}
    strat = {"SEQUENTIAL": "Sequential", "THREAD_PER_FILE": "Thread per file", "POOL": "Pool"}
    h = ['<table class="data raw"><caption>Table 7. Execution time (s) of every run, in the order they ran.</caption>',
         "<tr><th>Part</th><th>Workload</th><th>Strategy</th><th>Thr.</th>"
         + "".join(f"<th>{i}</th>" for i in range(1, 11)) + "<th>Average</th><th>CV</th></tr>"]
    for r in rows:
        h.append(f"<tr><td>{r['part']}</td><td>{task[r['task']]}</td><td>{strat[r['strategy']]}</td><td>{r['threads']}</td>"
                 + "".join(f"<td>{x:.3f}</td>" for x in r["runs"])
                 + f"<td><b>{r['mean']:.3f}</b></td><td>{r['cv']:.1f}%</td></tr>")
    h.append("</table>")
    return "\n".join(h)


body = (HERE / "report.html").read_text(encoding="utf8")
body = re.sub(r"\{\{SVG:(\w+)\}\}", lambda m: svg(m.group(1)), body)
body = re.sub(r"\{\{IMG:(\w+)\}\}", lambda m: img(m.group(1)), body)
body = body.replace("{{RAW}}", raw_table())
html = f"""<!DOCTYPE html><html lang="en"><head><meta charset="utf-8">
<title>Performance Evaluation of Multithreaded File Processing</title><style>{CSS}</style></head><body>{body}</body></html>"""
out_html = HERE / "report_print.html"
out_html.write_text(html, encoding="utf8")
pdf = ROOT / "Tatreez_Report.pdf"
subprocess.run([EDGE, "--headless", "--disable-gpu", "--no-pdf-header-footer", f"--print-to-pdf={pdf}",
                out_html.resolve().as_uri()], check=True, capture_output=True)
print(pdf, pdf.stat().st_size // 1024, "KB")
