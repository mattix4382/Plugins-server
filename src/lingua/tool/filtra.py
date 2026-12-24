import re,collections
r=[];c=collections.Counter()
for l in open('tutte.tsv',encoding='utf8',newline='\n').read().split('\n'):
    if '\t' not in l: continue
    s,t=l.split('\t',1)
    p=re.sub(r'§.|\{\d+\}','',t)
    if not re.search(r'[A-Za-zàèéìòù]{2,}',p): continue
    if re.fullmatch(r'\s*[a-zA-Z0-9_.:/\-\[\]\$%()<>=,;#*?\\+|^&{}\']+\s*',p) and '§' not in t and not re.match(r'^[A-ZÀ-Ù][a-zàèéìòù]+[!.:]?$',p.strip()): continue
    r.append((s,t)); c[s.split('/')[0]]+=1
open('da.tsv','w',encoding='utf8').write('\n'.join(a+'\t'+b for a,b in r))
print(len(r),sum(len(b) for a,b in r)); print(c)
