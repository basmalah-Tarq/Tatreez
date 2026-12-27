"""Builds the report: report.html + figures -> report_print.html -> Tatreez_Report.pdf (printed with Edge).

Usage: python build_report.py   (run charts.py first)
"""
import base64,json,re,subprocess,sys
from pathlib import Path
H=Path(__file__).resolve().parent; T=H.parent; R=H
b=lambda p:"data:image/png;base64,"+base64.b64encode(p.read_bytes()).decode()
CSS="""@page{size:A4;margin:20mm 22mm 20mm 22mm;@bottom-center{content:"Page " counter(page) " of " counter(pages);font:9pt 'Times New Roman';color:#555}}
*{box-sizing:border-box;-webkit-print-color-adjust:exact;print-color-adjust:exact}
body{font:11.5pt/1.42 'Times New Roman',serif;color:#111;margin:0;text-align:justify}
p{margin:0 0 2.6mm;orphans:3;widows:3}.kn{break-after:avoid}
h1{font-size:16pt;line-height:1.3;text-align:center;color:#1F3864;margin:4mm 0}
h2{font-size:14pt;color:#1F3864;margin:5.5mm 0 2.2mm;break-after:avoid;text-align:left}
h3{font-size:12pt;color:#1F3864;margin:4.2mm 0 1.8mm;break-after:avoid;text-align:left}
.pb{break-before:page;margin-top:0}
.lh{display:flex;align-items:center;justify-content:space-between;text-align:center;border-bottom:1.5pt solid #1F3864;padding-bottom:3mm;line-height:1.35;color:#1F3864}.lh img{height:21mm}
ul,ol{margin:0 0 2.6mm;padding-left:7mm}li{margin-bottom:1.1mm;break-inside:avoid}
code{font-size:1em;font-family:'Times New Roman',serif;font-style:italic}a{color:#1F3864}
table{width:100%;border-collapse:collapse;margin:1.5mm 0 4mm;font-size:10.5pt;line-height:1.3;text-align:left;break-inside:avoid}
th,td{border:.6pt solid #8a94a6;padding:1.1mm 2mm;vertical-align:middle}
.data th{background:#1F3864;color:#fff}.info th{background:#E9EDF4;width:25mm;white-space:nowrap}
caption,figcaption{font-size:10.5pt;text-align:center;line-height:1.3}caption{padding-bottom:1.5mm;font-weight:bold}figcaption{margin-top:1.8mm}
.k td:first-child{font-weight:bold;width:13mm}.k td:nth-child(3){width:25mm}.k3 td:first-child{width:46mm;font-weight:bold}
.c th,.c td{text-align:center;padding:1mm .8mm;font-size:10pt}.hl td{background:#EEF2F8}
figure{margin:1mm 0 5mm;break-inside:avoid;text-align:center}
figure img{display:block;width:100%;border:.8pt solid #8a94a6}.chart img{padding:2mm 6mm}.shot img{padding:0}
.refs{list-style:none;padding:0;counter-reset:r}.refs li{counter-increment:r;padding-left:9mm;position:relative;margin-bottom:1.6mm}.refs li:before{content:"[" counter(r) "]";position:absolute;left:0}
.raw{font-size:8.6pt}.raw th,.raw td{padding:1.15mm .5mm;text-align:center}"""
S=json.load(open(R/"fig"/"stats.json"))
W={"COUNT":"Counting","SHA256":"SHA-256"}; Z={"SEQUENTIAL":"No threads","THREAD_PER_FILE":"One per file","POOL":"Pool"}
D={(r["task"],r["threads"]):r for r in S if r["part"]=="D"}; N=sorted({k[1] for k in D}); best={t:min(D[t,n]["mean"] for n in N) for t in W}
pd=""
for n in N:
    pd+=f'<tr{" class=hl" if n==8 else ""}><td><b>{n}</b></td>'
    for t in W:
        r=D[t,n]; m=f'{r["mean"]:.3f}'; m=f"<b>{m}</b>" if r["mean"]==best[t] else m
        pd+=f'<td>{m}</td><td>{r["cv"]:.1f}%</td><td>{r["speedup"]:.2f}</td><td>{r["efficiency"]:.1f}%</td>'
    pd+="</tr>"
raw='<table class="data raw"><caption>Table 7. The time of every run in seconds.</caption><tr><th>Part</th><th>Work</th><th>How it runs</th><th>Threads</th>'+"".join(f"<th>{i}</th>" for i in range(1,11))+"<th>Avg</th><th>CV</th></tr>"
for r in S: raw+=f'<tr><td>{r["part"]}</td><td>{W[r["task"]]}</td><td>{Z[r["strategy"]]}</td><td>{r["threads"]}</td>'+"".join(f"<td>{x:.3f}</td>" for x in r["runs"])+f'<td><b>{r["mean"]:.3f}</b></td><td>{r["cv"]:.1f}%</td></tr>'
raw+="</table>"
x=(H/"report.html").read_text(encoding="utf8").replace("{{PARTD}}",pd).replace("{{RAW}}",raw)
x=re.sub(r"\{\{B:(\w+)\}\}",lambda m:b(R/"brand"/f"{m[1]}.png"),x)
x=re.sub(r"<figure([^>]*)>\{\{F:(\w+)\}\}",lambda m:f'<figure class="chart{" pb" if "pb" in m[1] else ""}"><img src="{b(H/"fig"/(m[2]+".png"))}">',x)
x=re.sub(r"\{\{S:(\w+)\}\}",lambda m:f'<img src="{b((R if m[1].startswith("live") else T)/(m[1]+".png"))}">',x)
(H/"report_print.html").write_text(f'<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><title>Assignment 2 - Threads</title><style>{CSS}</style></head><body>{x}</body></html>',encoding="utf8")
out=Path(sys.argv[1]).resolve() if len(sys.argv)>1 else T.parent/"Tatreez_Report.pdf"
subprocess.run([r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe","--headless","--disable-gpu","--no-pdf-header-footer",f"--print-to-pdf={out}",(H/"report_print.html").as_uri()],check=True,capture_output=True,timeout=90)
print(out, out.stat().st_size//1024, "KB")
