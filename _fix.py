# -*- coding: utf-8 -*-
import re, io
p = "src/com/exam/service/KaoyanCalendarService.java"
s = io.open(p, encoding="utf-8").read()
print("len", len(s))
i = s.find('official("intro"')
print("i", i)
seg = s[i:i+120]
print(repr(seg))
m = re.search(r'(official\("[^"]*",\s*"[^"]*",\s*"[^"]*",)\s*""\s*,', seg)
print("match", bool(m))
print(m.group(0) if m else None)
