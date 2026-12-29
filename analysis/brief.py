"""brief.py REPLAY SIDE R1: early.py in one line a soldier: stints as job letters with rounds, target, tiles painted; x = explore, t = tower, r = refill, p = paint, s = srp, w = wait, k = keep; end place and paint. First line: towers of ours with rounds, ruins first seen"""
import subprocess,sys,re
o=subprocess.run(['python3','/tmp/lab/early.py']+sys.argv[1:4],capture_output=True,text=True).stdout.split('\n')
cur=None; L=[]
def flush():
    if cur: print('  '+cur+' '+' '.join(L))
for l in o:
    if l.startswith('soldier'):
        flush(); m=re.match(r'soldier (\d+) born (r\d+) at \((\d+), (\d+)\)',l); cur='%s %s@%s,%s:'%(m.group(1)[-4:],m.group(2),m.group(3),m.group(4)); L=[]
    elif l.startswith('   r'):
        m=re.match(r'\s+r(\d+)-(\d+) (\S+) (\S+) "(.*)" painted (\d+); ends at \((\d+), (\d+)\) with (\S+)',l)
        if not m: continue
        a,b,j,t,why,p,x,y,pa=m.groups(); c={'explore':'x','tower':'T','refill':'R','paint':'p','srp':'S','wait':'w','keep':'k','attack':'A','ring':'g'}.get(j,j)
        if L and c in 'xp' and L[-1][0]==c: L.pop() if False else None
        if L and c=='p' and L[-1].startswith('p'): L[-1]=re.sub(r'-\d+',"-"+b,L[-1]); continue
        if L and c=='x' and L[-1].startswith('x'): L[-1]=re.sub(r'-\d+.*','-%s>%s,%s'%(b,x,y),L[-1]); continue
        L.append('%s%s-%s%s'%(c,a,b,('[%s +%s]%s'%(t,p,pa) if c in 'TSAg' else '>%s,%s:%s'%(x,y,pa))))
    elif l and not l.startswith('theirs ruins'): print(l[:330])
flush()
