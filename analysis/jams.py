"""jams.py TEAM:BATCH SIZES R0-R1[,..] [show]: both sides' units that stand still although they could move (movement cooldown under 10 when the turn began), by type: share of the turns, neighbours of their own side while standing; ours by job;
packs: the still turns of ours that happen in 9x9 blocks with 6+ units of ours, by how narrow the ground is there (free tiles in the 9x9), near an own tower (4), near an enemy tower (5); show: the five worst blocks of every map"""
import sys, os, collections
sys.path.insert(0,'/home/user/bc25/arena/tools'); os.chdir('/home/user/bc25/arena')
import mech25
from multiprocessing import Pool
SZ={l.split()[0]:l.split()[1] for l in open('maptags.txt') if len(l.split())>2 and l[0]!='#'}
W=[tuple(map(int,w.split('-'))) for w in sys.argv[3].split(',')]
def job(a):
    f,us,name=a; C=collections.Counter(); ty={}; tm={}; pos={}; mcd={}; wall=set(); jb={}; tw={}; cur=0; occ={}; still=[]; B=collections.Counter(); wd=ht=0
    def flush(r):
        w=next((w for w in W if w[0]<=r<=w[1]),None)
        if w:
            for u,x,y in still:
                s=tm[u]==us; t=ty[u]; n=sum(1 for dx in (-1,0,1) for dy in (-1,0,1) if (dx or dy) and occ.get((x+dx,y+dy))==tm[u])
                C[w,s,t,'still']+=1; C[w,s,t,'nb']+=n
                if s:
                    C[w,'job',t,jb.get(u,'?')]+=1
                    m=sum(1 for dx in range(-4,5) for dy in range(-4,5) if occ.get((x+dx,y+dy))==us)
                    fr=sum(1 for dx in range(-4,5) for dy in range(-4,5) if 0<=x+dx<wd and 0<=y+dy<ht and (x+dx,y+dy) not in wall)
                    ow=any(max(abs(a-x),abs(b-y))<=4 for (a,b),o in tw.values() if o==us); en=any(max(abs(a-x),abs(b-y))<=5 for (a,b),o in tw.values() if o!=us)
                    C[w,'pack',m>=7]+=1
                    if m>=7: C[w,'fr',0 if fr<45 else 1 if fr<60 else 2]+=1; C[w,'at','enemy tower' if en else 'own tower' if ow else 'neither']+=1
                    B[w,x//6,y//6]+=1
        still.clear()
    for l in open(mech25.dump(f),encoding='utf-8',errors='replace'):
        a=l[0]
        if a=='T' and l[1]==' ':
            q=l.split(' ',9); u=q[2]; r=int(q[1])
            if r!=cur: flush(cur); cur=r
            t=ty.get(u)
            if t is None or t<4: continue
            x,y=int(q[3]),int(q[4]); w=next((w for w in W if w[0]<=r<=w[1]),None)
            if w: C[w,tm[u]==us,t,'turn']+=1
            o=pos.get(u)
            if o==(x,y) and mcd.get(u,99)<20: still.append((u,x,y))      # cooldown falls by 10 at the start of the turn
            if o!=(x,y):
                if o and occ.get(o): occ.pop(o,None)
                occ[(x,y)]=tm[u]
            pos[u]=(x,y); mcd[u]=int(q[7])
        elif a=='E':
            z=l.split(' ',5); k=z[3]; u=z[2]
            if k=='SPAWN':
                z=l.split(); t=int(z[6]); ty[z[4]]=t; tm[z[4]]=int(z[5]); p=(int(z[7]),int(z[8]))
                if t<4: tw[z[4]]=(p,int(z[5])); occ[p]=int(z[5])
                else: pos[z[4]]=p; occ[p]=int(z[5])
            elif k=='DIE':
                v=l.split()[4]; p=pos.pop(v,None) or (tw.get(v) or (None,))[0]; tw.pop(v,None)
                if p: occ.pop(p,None)
            elif k=='IND' and ty.get(u,0)>3:
                p=l.split(' ',4)[4].split('|')
                if len(p)>1: jb[u]=p[1].strip()
        elif a=='D' and l.startswith('DIED'):
            v=l.split()[2]; p=pos.pop(v,None) or (tw.get(v) or (None,))[0]; tw.pop(v,None)
            if p: occ.pop(p,None)
        elif a=='T' and l.startswith('TYPE'):
            z=l.split(); tm[z[1]]=int(z[2]); ty[z[1]]=int(z[3])
            if int(z[3])<4 and z[1] not in tw and cur==0: p=(int(z[4]),int(z[5])); tw[z[1]]=(p,int(z[2])); occ[p]=int(z[2])
        elif a=='M' and l.startswith('MAP'): wd,ht=int(l.split()[2]),int(l.split()[3])
        elif a=='R' and l.startswith('ROW'):
            z=l.split(None,2); y=int(z[1])
            for x,c in enumerate(z[2].rstrip('\n')):
                if c in '#R': wall.add((x,y))
    flush(cur)
    return name,C,B
if __name__=='__main__':
    tn,bt=sys.argv[1].split(':'); J=[]
    for l in open('out/%s/results.txt'%bt):
        p=l.split()
        if len(p)<5 or p[3] not in 'AB' or SZ.get(p[2]) not in sys.argv[2]: continue
        f='out/%s/%s-vs-%s-on-%s.bc25'%(bt,p[0],p[1],p[2])
        if os.path.exists(f): J.append((f,1 if p[0]!='v57_Optimaler' else 2,p[2]+(':A' if p[0]!='v57_Optimaler' else ':B')))
    T=collections.Counter(); BB={}
    with Pool(int(os.environ.get('NP','3'))) as Q:
        for nm,c,b in Q.imap_unordered(job,J): T.update(c); BB[nm]=b
    print(sys.argv[1],sys.argv[2],len(J),'games')
    N={4:'soldier',5:'splasher',6:'mopper'}
    for w in W:
        for s in (True,False):
            print('r%d-%d %s '%(*w,'ours  ' if s else 'theirs')+' | '.join('%s: still %2.0f%% of %5.0f turns, %3.1f neighbours'%(N[t],100*T[w,s,t,'still']/max(1,T[w,s,t,'turn']),T[w,s,t,'turn']/len(J),T[w,s,t,'nb']/max(1,T[w,s,t,'still'])) for t in (4,5,6)))
        for t in (4,5,6):
            L=sorted(((v,q[3]) for q,v in T.items() if q[:3]==(w,'job',t)),reverse=True); n=max(1,sum(v for v,_ in L)); print('      %-8s still by job: '%N[t]+' '.join('%s %d%%'%(k,100*v/n) for v,k in L[:8]))
        k=max(1,T[w,'pack',True]+T[w,'pack',False]); m=max(1,T[w,'pack',True])
        print('      in packs of 7+ (9x9): %d%% of the still turns; ground there under 45 free tiles %d%%, 45-59 %d%%, 60+ %d%%; '%(100*T[w,'pack',True]/k,*(100*T[w,'fr',i]/m for i in (0,1,2)))+', '.join('%s %d%%'%(q,100*T[w,'at',q]/m) for q in ('enemy tower','own tower','neither')))
        if 'show' in sys.argv:
            for nm,b in sorted(BB.items()): print('      ',nm,' '.join('(%d,%d) %d'%(q[1]*6+3,q[2]*6+3,v) for q,v in sorted(((q,v) for q,v in b.items() if q[0]==w),key=lambda x:-x[1])[:6]))
