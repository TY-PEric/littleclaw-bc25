"""waitq.py TEAM:BATCH SIZES R0-R1[,..]: units of ours waiting for paint at our towers: every round, for each tower the units with the job refill and this tower as target within 3 steps; and the births:
how many waiting units stood there when a unit was made (share of births and of their paint), by tower kind; how long a refill trip takes in all, waiting part, paint got; how full the waiting are"""
import sys, os, collections
sys.path.insert(0,'/home/user/bc25/arena/tools'); os.chdir('/home/user/bc25/arena')
import mech25
from multiprocessing import Pool
SZ={l.split()[0]:l.split()[1] for l in open('maptags.txt') if len(l.split())>2 and l[0]!='#'}
W=[tuple(map(int,w.split('-'))) for w in sys.argv[3].split(',')]; COST={4:200,5:300,6:100}
def job(a):
    f,us=a; C=collections.Counter(); ty={}; tm={}; pos={}; pt={}; tgt={}; tw={}; trip={}; cur=0; wd=None
    def snap(r):
        w=next((w for w in W if w[0]<=r<=w[1]),None)
        if not w: return
        q=collections.Counter()
        for u,t in tgt.items():
            if t and u in pos and max(abs(pos[u][0]-t[0]),abs(pos[u][1]-t[1]))<=3: q[t]+=1; C[w,'wait']+=1; C[w,'wpaint']+=pt.get(u,0)
        C[w,'r']+=1; C[w,'tow']+=len(tw)
        for t in tw.values(): C[w,'q',min(5,q[t[0]])]+=1
    for l in open(mech25.dump(f),encoding='utf-8',errors='replace'):
        a=l[0]
        if a=='T' and l[1]==' ':
            q=l.split(' ',7); r=int(q[1]); u=q[2]
            if r!=cur: snap(cur); cur=r
            if tm.get(u)==us:
                pos[u]=(int(q[3]),int(q[4])); pt[u]=int(q[6])
        elif a=='E':
            z=l.split(' ',4); k=z[3]; r=int(z[1]); u=z[2]
            if k=='SPAWN':
                z=l.split(); ty[z[4]]=int(z[6]); tm[z[4]]=int(z[5])
                if tm[z[4]]==us and int(z[6])<4: tw[z[4]]=((int(z[7]),int(z[8])),int(z[6]))
                elif tm[z[4]]==us:
                    w=next((w for w in W if w[0]<=r<=w[1]),None); t=tw.get(u)
                    if w and t:
                        n=sum(1 for v,g in tgt.items() if g==t[0] and v in pos and max(abs(pos[v][0]-g[0]),abs(pos[v][1]-g[1]))<=3)
                        C[w,'born',min(5,n)]+=1; C[w,'bp',min(5,n)]+=COST[int(z[6])]; C[w,'bk',t[1]]+=1
            elif k=='DIE': z=l.split(); pos.pop(z[4],None); tw.pop(z[4],None); tgt.pop(z[4],None)
            elif k=='IND' and tm.get(u)==us and ty.get(u,0)>3:
                p=z[4].split('|') if len(z)>4 else []; o=tgt.get(u); n=None
                if len(p)>2 and p[1].strip()=='refill':
                    try: x,y=p[2].split(','); n=(int(x),int(y))
                    except Exception: n=None
                w=next((w for w in W if w[0]<=r<=w[1]),None)
                if n and u not in trip: trip[u]=[r,0,pt.get(u,0),ty[u]]
                if n and u in pos and max(abs(pos[u][0]-n[0]),abs(pos[u][1]-n[1]))<=2: trip[u][1]+=1
                if not n and u in trip:
                    s=trip.pop(u)
                    if w: C[w,'trip',s[3]]+=1; C[w,'tt',s[3]]+=r-s[0]; C[w,'tw',s[3]]+=s[1]; C[w,'tg',s[3]]+=max(0,pt.get(u,0)-s[2])
                tgt[u]=n
        elif a=='D' and l.startswith('DIED'): z=l.split(); pos.pop(z[2],None); tw.pop(z[2],None); tgt.pop(z[2],None)
        elif a=='T' and l.startswith('TYPE'):
            z=l.split(); tm[z[1]]=int(z[2]); ty[z[1]]=int(z[3])
            if int(z[3])<4 and int(z[2])==us: tw[z[1]]=((int(z[4]),int(z[5])),int(z[3]))
    return C
if __name__=='__main__':
    tn,bt=sys.argv[1].split(':'); J=[]
    for l in open('out/%s/results.txt'%bt):
        p=l.split()
        if len(p)<5 or p[3] not in 'AB' or SZ.get(p[2]) not in sys.argv[2]: continue
        f='out/%s/%s-vs-%s-on-%s.bc25'%(bt,p[0],p[1],p[2])
        if os.path.exists(f): J.append((f,1 if p[0]!='v57_Optimaler' else 2))
    T=collections.Counter()
    with Pool(int(os.environ.get('NP','3'))) as Q:
        for c in Q.imap_unordered(job,J): T.update(c)
    print(sys.argv[1],sys.argv[2],len(J),'games')
    for w in W:
        R=max(1,T[w,'r']); q=[T[w,'q',i] for i in range(6)]; b=[T[w,'born',i] for i in range(6)]; bp=[T[w,'bp',i] for i in range(6)]; n=max(1,sum(b))
        print('r%d-%d: %.1f towers, %.1f units waiting within 3 steps with %.0f paint | towers by waiting units 0..5+: %s'%(*w,T[w,'tow']/R,T[w,'wait']/R,T[w,'wpaint']/max(1,T[w,'wait']),' '.join('%d%%'%(100*x/max(1,sum(q))) for x in q)))
        print('      births %.1f a round, with 0..5+ waiting there: %s | paint of births %.0f a round, with 1+ waiting %d%%, 2+ %d%%, 3+ %d%%'%(n/R,' '.join('%d%%'%(100*x/n) for x in b),sum(bp)/R,100*sum(bp[1:])/max(1,sum(bp)),100*sum(bp[2:])/max(1,sum(bp)),100*sum(bp[3:])/max(1,sum(bp))))
        for t,nm in ((4,'soldier'),(5,'splasher'),(6,'mopper')):
            k=max(1,T[w,'trip',t]); print('      %-8s %4.2f trips ended a round, %4.1f turns long, %4.1f of them within 2 steps of the tower, %3.0f paint got'%(nm,k/R,T[w,'tt',t]/k,T[w,'tw',t]/k,T[w,'tg',t]/k))
