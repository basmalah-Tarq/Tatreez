"""Builds the dataset: streams HDFS.log out of the Loghub archive and writes 10 files of about 90 MB each,
cut at line borders. Usage: python tools_split.py download/HDFS_v1.zip data"""
import sys, zipfile, os
src, out = sys.argv[1], sys.argv[2]
TARGET, FILES = 88 * 1024 * 1024, 10
os.makedirs(out, exist_ok=True)
with zipfile.ZipFile(src) as z, z.open("HDFS.log") as f:
    for i in range(1, FILES + 1):
        size = 0
        with open(os.path.join(out, f"hdfs_{i:02d}.log"), "wb") as o:
            while size < TARGET:
                chunk = f.readlines(4 << 20)
                if not chunk: break
                o.writelines(chunk); size += sum(map(len, chunk))
        print(f"hdfs_{i:02d}.log", size)
