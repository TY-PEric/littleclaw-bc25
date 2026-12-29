"""turns25.py TEAM:BATCH[+B] SIZES R0-R1[,..]: what new towers stand on: for both sides, new towers a game by window: on a fresh ruin, own tower rebuilt as the same kind (forge), own money tower come back as paint (turned),
paint come back as money, taken over from the enemy; by kind"""
import sys, os, collections
sys.path.insert(0,'/home/user/bc25/arena/tools'); os.chdir('/home/user/bc25/arena')
import mech25
from multiprocessing import Pool
SZ={l.split()[0]:l.split()[1] for l in open('maptags.txt') if len(l.split())>2 and l[0]!='#'}
W=[tuple(map(int,w.split('-'))) for w in sys.argv[3].split(',')] if len(sys.argv)>3 else []
KN={1:'P',2:'M',3:'D'}
def job(a):
    f,us=a; ty={}; tm={}; last={}; C=collections.Counter(); end=0; seen=False
    for l in open(mech25.dump(f),encoding='utf-8',errors='replace'):
        a=l[0]
        if a=='E' and l[1]==' ':
            seen=True; z=l.split(None,4); k=z[3]
            if k=='SPAWN':
                z=l.split(); v=z[4]; t=int(z[6])
                if t<4:
                    p=(z[7],z[8]); r=int(z[1]); me=z[5]==us; ty[v]=t; tm[v]=z[5]; o=last.get(p)
                    kind='fresh' if o is None else ('taken' if o[0]!=z[5] else 'same' if o[1]==t else 'turned '+KN[o[1]]+KN[t])
                    for i,(a0,b0) in enumerate(W):
                        if a0<=r<=b0: C[i,me,kind,KN[t]]+=1
                    last[p]=(z[5],t)
            end=int(z[1])
        elif a=='T' and l.startswith('TYPE'):
            z=l.split()
            if int(z[3])<4 and not seen: ty[z[1]]=int(z[3]); tm[z[1]]=z[2]; last.setdefault((z[4],z[5]),(z[2],int(z[3])))
    return C,[max(0,min(1,(end-a0)/(b0-a0+1))) for a0,b0 in W]
if __name__=='__main__':
    team,bs=sys.argv[1].split(':'); js=[]
    for b in bs.split('+'):
        for l in open('out/%s/results.txt'%b):
            p=l.split()
            if len(p)<5 or p[3] not in 'AB' or team not in p[:2] or SZ.get(p[2],'?') not in sys.argv[2]: continue
            js.append(('out/%s/%s-vs-%s-on-%s.bc25'%(b,p[0],p[1],p[2]),'1' if p[0]==team else '2'))
    T=collections.Counter(); N=[0]*len(W)
    with Pool(int(os.environ.get('NP','2'))) as P:
        for C,e in P.imap_unordered(job,js):
            for k,v in C.items(): T[k]+=v
            N=[x+y for x,y in zip(N,e)]
    print(team,bs,sys.argv[2],len(js),'games; new towers a game')
    for i,w in enumerate(W):
        n=N[i] or 1
        for me in (True,False):
            ks=sorted({(k[2],k[3]) for k in T if k[0]==i and k[1]==me})
            print('r%d-%d %-6s '%(w[0],w[1],'ours' if me else 'theirs')+'  '.join('%s %s %.2f'%(a,b,T[i,me,a,b]/n) for a,b in ks))
