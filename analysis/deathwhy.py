"""deathwhy.py TEAM:BATCH[+B] SIZES R0-R1[,..]: how units die, both sides, a game, by type: starved (paint 0 at its last turn), shot by towers (paint left), paint it still held, age, turns with paint 0 before death,
last job (ours), distance to the nearest own tower at death, and the ground it stood on"""
import sys, os, collections
sys.path.insert(0,'/home/user/bc25/arena/tools'); os.chdir('/home/user/bc25/arena')
import mech25
from multiprocessing import Pool
SZ={l.split()[0]:l.split()[1] for l in open('maptags.txt') if len(l.split())>2 and l[0]!='#'}
W=[tuple(map(int,w.split('-'))) for w in sys.argv[3].split(',')] if len(sys.argv)>3 else []
NM={4:'soldier',5:'splasher',6:'mopper'}
def job(a):
    f,us=a; ty={}; tm={}; st={}; born={}; tw={}; col={}; dry={}; jb={}; hist={}; C=collections.defaultdict(collections.Counter); alive=collections.Counter(); cur=0; dm={}
    def dead(v,r):
        t=ty.get(v,0)
        if t<4 or v not in st: return
        s=tm[v]==us; alive[s,t]-=1; x,y,hp,p=st[v]
        for i,(a,b) in enumerate(W):
            if a<=r<=b:
                c=C[i,s,t]; c['n']+=1; c['age']+=r-born.get(v,0); c['held']+=p
                k='starved' if p==0 and not dm.get(v) else 'both' if p==0 else 'shot' if dm.get(v) else 'other'
                c[k]+=1; c['dryturns']+=dry.get(v,0)
                d=min([max(abs(x-q[0]),abs(y-q[1])) for q,z in tw.values() if z==tm[v]] or [99]); c['d']+=d
                g=col.get((x,y)); c['on own' if g==tm[v] else 'on enemy' if g else 'on neutral']+=1
                if s: c['job '+jb.get(v,'?')]+=1
    for l in open(mech25.dump(f),encoding='utf-8',errors='replace'):
        a=l[0]
        if a=='T' and l[1]==' ':
            q=l.split(); u=q[2]; r=int(q[1])
            if r!=cur:
                cur=r
                for i,(a0,b0) in enumerate(W):
                    if a0<=r<=b0:
                        for k,v in alive.items(): C[i,k[0],k[1]]['unit turns']+=v
            if ty.get(u,0)>3: st[u]=(int(q[3]),int(q[4]),int(q[5]),int(q[6])); dry[u]=dry.get(u,0)+1 if int(q[6])==0 else 0
        elif a=='E':
            z=l.split(None,5); k=z[3]; u=z[2]
            if k=='IND':
                if tm.get(u)==us: p=l.split('|'); jb[u]=p[1] if len(p)>1 else '?'
            elif k=='SPAWN':
                z=l.split(); t=int(z[6]); v=z[4]; ty[v]=t; tm[v]=z[5]; p=(int(z[7]),int(z[8]))
                if t<4: tw[v]=(p,z[5])
                else: st[v]=p+(0,99); born[v]=int(z[1]); alive[z[5]==us,t]+=1
            elif k=='DMG':
                if ty.get(z[4],0)>3: dm[z[4]]=int(z[1])
            elif k=='PAINT': col[(int(z[4]),int(l.split()[5]))]=tm.get(u)
            elif k=='UNPAINT': col.pop((int(z[4]),int(l.split()[5])),None)
            elif k=='DIE': dead(z[4],int(z[1])); tw.pop(z[4],None); st.pop(z[4],None)
        elif a=='D' and l.startswith('DIED'): z=l.split(); dead(z[2],int(z[1])); tw.pop(z[2],None); st.pop(z[2],None)
        elif a=='T' and l.startswith('TYPE'):
            z=l.split(); tm[z[1]]=z[2]; ty[z[1]]=int(z[3])
            if int(z[3])<4 and z[1] not in tw and cur==0: tw[z[1]]=((int(z[4]),int(z[5])),z[2])
    return C
if __name__=='__main__':
    team,bs=sys.argv[1].split(':'); js=[]
    for b in bs.split('+'):
        for l in open('out/%s/results.txt'%b):
            p=l.split()
            if len(p)<5 or p[3] not in 'AB' or team not in p[:2] or SZ.get(p[2],'?') not in sys.argv[2]: continue
            js.append(('out/%s/%s-vs-%s-on-%s.bc25'%(b,p[0],p[1],p[2]),'1' if p[0]==team else '2'))
    T=collections.defaultdict(collections.Counter); N=0
    with Pool(int(os.environ.get('NP','3'))) as P:
        for C in P.imap_unordered(job,js):
            N+=1
            for k,c in C.items(): T[k]+=c
    print(team,bs,sys.argv[2],N,'games')
    for i,w in enumerate(W):
        print('rounds %d-%d'%w)
        for s in (True,False):
            for t in (4,5,6):
                c=T[i,s,t]; n=c['n'] or 1; g=lambda k: 100*c[k]/n
                print('  %-6s %-8s died %.1f a game (%.2f per 100 unit turns) | starved %.0f%%, shot %.0f%%, both %.0f%%, other %.0f%% | held %.0f, age %.0f, dry turns %.1f, %.1f from own tower | own %.0f%% neutral %.0f%% enemy %.0f%%%s'%('ours' if s else 'theirs',NM[t],c['n']/N,100*c['n']/max(1,c['unit turns']),g('starved'),g('shot'),g('both'),g('other'),c['held']/n,c['age']/n,c['dryturns']/n,c['d']/n,g('on own'),g('on neutral'),g('on enemy'),' | '+' '.join('%s %.0f%%'%(k[4:],100*v/n) for k,v in sorted(((k,v) for k,v in c.items() if k.startswith('job ')),key=lambda z:-z[1])[:6]) if s else ''))
