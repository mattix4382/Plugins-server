# Mette insieme tutte le traduzioni in res/dizionario.txt:  sorgente \t it \t en \t es   ("-" = nessuna)
import re,glob
out=[];visti=set();scarti=[]
def lett(s): return len(re.findall(r'[A-Za-zÀ-ÿ\u0250-\u02af\u1d00-\u1d7f\ua720-\ua7ff]',re.sub(r'§.|\{\d+\}|⟦[^⟧]*⟧','',s)))
def nudo(s): return re.sub(r'§.|⟦[^⟧]*⟧','',s).strip()
def metti(s,it,en,es,minimo=1):
    k=re.sub(r'\{\d+\}','{}',nudo(s))
    if lett(s)<minimo or k in visti: return
    n=lambda t: '-' if not t or nudo(t)==nudo(s) else t
    r=[n(it),n(en),n(es)]
    if r==['-']*3: return
    for t in r:
        if t!='-':
            m=set(re.findall(r'\{(\d+)\}',t))-set(re.findall(r'\{(\d+)\}',s))
            if m: scarti.append((s,t,m)); return
    visti.add(k); out.append('\t'.join(x.replace('\n','\\n').replace('\t',' ') for x in [s]+r))
PIC=str.maketrans(dict(zip('ABCDEFGHIJKLMNOPQRSTUVWXYZ',"ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ")))
def pic(t): return t[1:].translate(PIC) if t.startswith('~') else t
def uni(t): return t.replace('\\n','\n')
# --- testi dei nostri plugin
amp=lambda t: re.sub(r'&([0-9a-fk-or])',r'§\1',t) if t.startswith('&') else t
n={}
for l in open('n.txt',encoding='utf8',newline='\n').read().split('\n'):
    i,t=l.split('|',1); n[int(i)]=amp(t.replace('\\n','\n').replace('\\\\','\\'))
SB=re.compile(r'^((?:\{\d+\}|§.|\s)*)(.*?)((?:\{\d+\}|§.|\s)*)$',re.S)
tr={}
for f in ['tr/1.txt','tr/2.txt','tr/3.txt']:
    for l in open(f,encoding='utf8').read().split('\n'):
        if l: i,e,s=l.split('¦'); tr[int(i)]=(uni(e),uni(s))
def completa(src,t):
    pre=SB.match(src)[1]
    # il prefisso {0} e i colori iniziali, se non li ho riscritti
    m=re.match(r'\{0\}',src)
    if m and '{0}' not in t: t='{0}'+(re.match(r'\{0\}((?:§.|\s)*)',src)[1] if not re.match(r'\s*§',t) else '')+t.lstrip() if '{0}' in pre else t
    elif not t.startswith('§') and not re.match(r'\{\d+\}',t) :
        m=re.match(r'(?:§.)+',src.lstrip()); t=(m[0] if m else '')+t
    return t
tutte=[amp(l.split('\t',1)[1].replace('\\n','\n').replace('\\\\','\\')) for l in open('da.tsv',encoding='utf8',newline='\n').read().split('\n')]
def chiave(t):
    k=re.sub(r'§.','',t); return re.sub(r'^(\{\d+\}|\s)+|(\{\d+\}|\s)+$','',k)
gr={}
for t in tutte: gr.setdefault(chiave(t),[]).append(t)
for i,(e,s) in tr.items():
    src=n[i]; E,S=completa(src,e),completa(src,s); metti(src,None,E,S)
    for v in gr.get(chiave(src),[]):
        if v==src or nudo(v)==nudo(src): continue
        # stessa frase ma con altri segnaposto ai bordi: rinumero
        a=[int(x) for x in re.findall(r'\{(\d+)\}',SB.match(src)[2])]; b=[int(x) for x in re.findall(r'\{(\d+)\}',SB.match(v)[2])]
        bordo=set(re.findall(r'\{(\d+)\}',SB.match(src)[1]+SB.match(src)[3])); mp=dict(zip(a,b))
        def f(t):
            t=re.sub(r'^\{0\}','',t) if '0' in bordo and 0 not in a else t
            if set(map(int,re.findall(r'\{(\d+)\}',t)))-set(a): return None
            t=re.sub(r'\{(\d+)\}',lambda m:'{%d}'%mp[int(m[1])],t)
            p,q=SB.match(v)[1],SB.match(v)[3]
            return p+re.sub(r'^\s+','',t).rstrip()+q
        x,y=f(E),f(S)
        if x and y: metti(v,None,x,y)
        else: scarti.append((v,'variante',src))
for l in open('tr/extra.txt',encoding='utf8').read().split('\n'):
    if l: a,b,c=map(uni,l.split('¦')); metti(a,None,b,c)
for l in open('tr/missioni.txt',encoding='utf8').read().split('\n'):
    if l:
        a,b,c=l.split('¦'); c=re.sub(r'^Mata (\d+ jugadores)',r'Mata a \1',c); metti(a,None,b,c)
for l in open('tr/incantesimi.txt',encoding='utf8').read().split('\n'):
    if l:
        a,b=l.split('¦'); metti(a,None,None,b)
        for r in ('I','II','III','IV','V'): metti(a+' '+r,None,None,b+' '+r)
nostre=len(out)
for l in open('tr/asta.txt',encoding='utf8').read().split('\n'):
    if l: a,b,c=l.split('¦'); metti(a,pic(b),None,pic(c))
asta=len(out)-nostre
# --- HuskHomes ed Essentials: traduzioni ufficiali
TAG=re.compile(r"<(/?)([a-zA-Z_#][^<>:]*?)((?::(?:'(?:[^'\\]|\\.)*'|\"(?:[^\"\\]|\\.)*\"|[^<>]*?))*)/?>")
def mini(t):
    """colori MiniMessage -> ⟦stile⟧, e i testi dentro gli hover a parte"""
    hov=[];st=[];r='';p=0
    # prima tolgo gli hover (il testo dentro ha altri tag)
    def h(m): hov.append(m[2]); return ''
    t=re.sub(r"<hover:show_text:(['\"])((?:(?!\1>).)*)\1>",h,t,flags=re.S).replace('</hover>','')
    t=re.sub(r"<click:[a-z_]+:(['\"])(?:(?!\1>).)*\1>",'',t).replace('</click>','').replace('<newline>','\n').replace('<br>','\n')
    for m in TAG.finditer(t):
        r+=t[p:m.start()]; p=m.end(); g=(m[2]+m[3]).lower()
        if m[1]:
            for j in range(len(st)-1,-1,-1):
                if st[j].split(':')[0]==m[2].lower().split(':')[0]: del st[j]; break
        elif g=='reset': st=[]
        else: st.append(g)
        r+='⟦'+'+'.join(st)+'⟧'
    return r+t[p:],hov
def coppia(src,tgt,campo,minimo):
    a,ha=mini(src); T=[mini(x) for x in tgt]
    metti(a,*[x[0] if c else None for x,c in zip(T,campo)],minimo=minimo)
    for j,h in enumerate(ha):
        if all(len(x[1])==len(ha) for x in T): coppia(h,[x[1][j] for x in T],campo,minimo)
def yml(f):
    d={}
    for l in open(f,encoding='utf8'):
        m=re.match(r"\s+([\w]+): (['\"])(.*)\2\s*$",l)
        if m: d[m[1]]=(m[3].replace("''","'") if m[2]=="'" else m[3].replace('\\"','"')).replace('\\n','\n')
    return {k:re.sub(r'%(\d+)%',lambda m:'{%d}'%(int(m[1])),v) for k,v in d.items()}
def prop(f):
    d={};t=open(f,encoding='utf8').read().replace('\\\n','')
    for l in t.split('\n'):
        if l.startswith('#') or '=' not in l: continue
        k,v=re.split(r'(?<!\\)=',l,maxsplit=1)
        if 'CommandUsage' in k or 'CommandDescription' in k: continue
        v=re.sub(r'\\u([0-9a-fA-F]{4})',lambda m:chr(int(m[1],16)),v); v=re.sub(r'\\(.)',lambda m:{'n':'\n','t':' '}.get(m[1],m[1]),v)
        d[k.strip()]=re.sub(r'\{(\d+)[^}]*\}',r'{\1}',v.replace("''","'"))
    return d
def unico(s):
    p=re.findall(r'\{(\d+)\}',s); return len(p)==len(set(p))
c0=len(out)
for d in ({'it':yml('ext/hh_it-it.yml'),'en':yml('ext/hh_en-gb.yml'),'es':yml('ext/hh_es-es.yml')},{'it':prop('ext/ess_it.properties'),'en':prop('ext/ess_en.properties'),'es':prop('ext/ess_es.properties')}):
    for k in d['it']:
        if k not in d['en'] or k not in d['es']: continue
        if not (unico(mini(d['it'][k])[0]) and unico(mini(d['en'][k])[0])): continue
        t=[d['it'][k],d['en'][k],d['es'][k]]; m=5 if '{' not in t[0] else 8
        coppia(t[0],t,(0,1,1),m); coppia(t[1],t,(1,0,1),m)
import os; os.makedirs('res',exist_ok=True)
open('res/dizionario.txt','w',encoding='utf8').write('\n'.join(out)+'\n')
print('nostre',nostre,'asta',asta,'ufficiali',len(out)-c0,'scarti',len(scarti))
for x in scarti[:25]: print(x)
# quali dei nostri testi (non da console) restano senza traduzione
manca=[i for i in n if i not in tr]
open('manca.txt','w',encoding='utf8').write('\n'.join(f'{i}|{n[i]}' for i in manca))
