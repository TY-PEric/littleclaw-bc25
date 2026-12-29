"""crowdbest.py TEAM:BATCH[+B] SIZES R0-R1[,..]: what crowding costs beyond need. At the end of every STEP-th round, for every unit of ours with a neighbour: the paint it loses there (allies within r2 2, towers too,
x2 on enemy paint; plus ground 1 neutral / 2 enemy), and the least it would lose on the best of the 9 tiles it could have ended on (free, passable, everybody else where he is). By job: turns, loss, what the best tile saves,
split into units that moved this turn and units that did not; and the loss if units were strewn at random over our paint"""
import sys, os, collections
sys.path.insert(0,'/home/user/bc25/arena/tools'); os.chdir('/home/user/bc25/arena')
import mech25
from multiprocessing import Pool
SZ={l.split()[0]:l.split()[1] for l in open('maptags.txt') if len(l.split())>2 and l[0]!='#'}
W=[tuple(map(int,w.split('-'))) for w in sys.argv[3].split(',')]; STEP=int(os.environ.get('STEP','5'))
def job(a):
    f,us,name=a; C=collections.Counter(); ty={}; tm={}; pos={}; prev={}; wall=set(); jb={}; tw={}; cur=0; occ={}; col={}; wd=ht=0; pnt={}; moved={}; cap={4:200,5:300,6:100}; ruin=set()
    ours='A' if us=='1' else 'B'
    def snap(r):
        w=next((w for w in W if w[0]<=r<=w[1]),None)
        if not w or r%STEP: return
        n0=0; land=sum(1 for v in col.values() if v==us)
        for u,p in pos.items():
            if tm.get(u)!=us or ty.get(u,0)<4: continue
            n0+=1; x,y=p
            def loss(q):
                n=0
                for dx in (-1,0,1):
                    for dy in (-1,0,1):
                        if (dx or dy) and occ.get((q[0]+dx,q[1]+dy)) and occ[(q[0]+dx,q[1]+dy)][0]==us and occ[(q[0]+dx,q[1]+dy)][1]!=u: n+=1
                c=col.get(q); g=0 if c==us else (1 if c is None else 2)
                return n*(2 if g==2 else 1)+g, n
            l0,n=loss(p); best=l0
            for dx in (-1,0,1):
                for dy in (-1,0,1):
                    q=(x+dx,y+dy)
                    if q==p or q in occ or q in wall or q in ruin or not (0<=q[0]<wd and 0<=q[1]<ht): continue
                    v=loss(q)[0]
                    if v<best: best=v
            k=(w,{4:'sol',5:'spl',6:'mop'}[ty[u]],jb.get(u,'?'),'moved' if moved.get(u)==r else 'still')
            C[k,'t']+=1; C[k,'l']+=l0; C[k,'b']+=best; C[k,'n']+=n
        C[w,'units']+=n0; C[w,'land']+=land; C[w,'snaps']+=1
    for l in open(mech25.dump(f),encoding='utf-8',errors='replace'):
        a=l[0]
        if a=='T' and l[1]==' ':
            q=l.split(' ',9); u=q[2]; r=int(q[1])
            if r!=cur: snap(cur); cur=r
            t=ty.get(u)
            if t is None or t<4: continue
            p=(int(q[3]),int(q[4])); o=pos.get(u)
            if o!=p:
                if o and occ.get(o,(0,0))[1]==u: occ.pop(o,None)
                occ[p]=(tm[u],u); moved[u]=r
            pos[u]=p
        elif a=='E':
            z=l.split(' ',5); k=z[3]; u=z[2]
            if k=='SPAWN':
                z=l.split(); t=int(z[6]); v=z[4]; ty[v]=t; tm[v]=z[5]; p=(int(z[7]),int(z[8])); occ[p]=(z[5],v)
                if t<4: tw[v]=p
                else: pos[v]=p
            elif k=='DIE':
                v=l.split()[4]; p=pos.pop(v,None) or tw.pop(v,None)
                if p and occ.get(p,(0,0))[1]==v: occ.pop(p,None)
            elif k=='PAINT': col[(int(z[4]),int(z[5].split()[0]))]=tm.get(u)
            elif k=='UNPAINT': col.pop((int(z[4]),int(z[5].split()[0])),None)
            elif k=='IND' and ty.get(u,0)>3:
                p=l.split(' ',4)[4].split('|')
                if len(p)>1: jb[u]=p[1].strip()
        elif a=='D' and l.startswith('DIED'):
            v=l.split()[2]; p=pos.pop(v,None) or tw.pop(v,None)
            if p and occ.get(p,(0,0))[1]==v: occ.pop(p,None)
        elif a=='T' and l.startswith('TYPE'):
            z=l.split(); tm[z[1]]=z[2]; ty[z[1]]=int(z[3])
            if int(z[3])<4 and z[1] not in tw and cur==0: p=(int(z[4]),int(z[5])); tw[z[1]]=p; occ[p]=(z[2],z[1])
        elif a=='M' and l.startswith('MAP'): wd,ht=int(l.split()[2]),int(l.split()[3])
        elif a=='R' and l.startswith('ROW'):
            z=l.split(None,2); y=int(z[1])
            for x,c in enumerate(z[2].rstrip('\n')):
                if c=='#': wall.add((x,y))
                elif c=='R': ruin.add((x,y))
                elif c in 'aA': col[(x,y)]='1'
                elif c in 'bB': col[(x,y)]='2'
    return C
if __name__=='__main__':
    team,bs=sys.argv[1].split(':'); js=[]
    for b in bs.split('+'):
        for f in sorted(os.listdir('out/'+b)):
            if not f.endswith('.bc25'): continue
            A,rest=f[:-5].split('-vs-'); B,mp=rest.split('-on-')
            if SZ.get(mp,'?') not in sys.argv[2] or team not in (A,B): continue
            js.append(('out/'+b+'/'+f,'1' if A==team else '2',mp))
    T=collections.Counter()
    with Pool(int(os.environ.get('NP','4'))) as p:
        for c in p.imap_unordered(job,js): T+=c
    g=len(js); print(team,bs,g,'games')
    for w in W:
        s=T[w,'snaps'] or 1; u=T[w,'units']/s; ld=T[w,'land']/s
        rows=collections.defaultdict(collections.Counter)
        for k,v in T.items():
            if len(k)==2 and isinstance(k[0],tuple) and len(k[0])==4 and k[0][0]==w: rows[k[0][1:]][k[1]]+=v
        tot=collections.Counter()
        for v in rows.values(): tot+=v
        n=tot['t'] or 1
        print('r%d-%d: %.0f units on %.0f own tiles (at random %.2f neighbours); a turn: loss %.2f, on the best of the 9 tiles %.2f, neighbours %.2f'%(w[0],w[1],u,ld,8*u/max(ld,1),tot['l']/n,tot['b']/n,tot['n']/n))
        for k,v in sorted(rows.items(),key=lambda z:-(z[1]['l']-z[1]['b']))[:16]:
            print('   %-3s %-9s %-5s %5.1f%% of turns | loss %.2f best %.2f | %4.1f%% of all that the best tile would save'%(*k,100*v['t']/n,v['l']/v['t'],v['b']/v['t'],100*(v['l']-v['b'])/max(1,tot['l']-tot['b'])))
