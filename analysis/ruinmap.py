"""ruinmap.py BATCH MAP TEAM R[,R..] : the map at a round: walls #, our/their paint a b, towers P M D (ours) p m d (theirs), free ruins: R clean, digits = tiles of the 5x5 in the other side's paint (the
enemy's, capped at 9), units S L O (soldier, splasher, mopper; lower case theirs); then the list of free ruins with who has how many tiles and the nearest units"""
import sys,os,glob
sys.path.insert(0,'/tmp/scratch/an'); os.chdir('/home/user/bc25/arena')
from labstat import dump
b,mp,team=sys.argv[1:4]; RS=list(map(int,sys.argv[4].split(','))); pre=sys.argv[5] if len(sys.argv)>5 else ''
for f in sorted(glob.glob('out/%s/%s*-on-%s.bc25'%(b,pre,mp))):
    rows={};us=None;ty={};tm={};col={};cur=0;now={}
    def show(r):
        W=len(rows[0]);H=len(rows); G=[[('#' if rows[y][x]=='#' else {0:'.',1:'a',2:'b'}[col.get((x,y),0)]) for x in range(W)] for y in range(H)]
        fr=[]
        tw={(x,y):(tm[i]==us,ty[i]) for i,(x,y) in now.items() if ty[i]<=3}
        for i,(x,y) in now.items():
            if ty[i]>3: G[y][x]={4:'S',5:'L',6:'O'}[ty[i]] if tm[i]==us else {4:'s',5:'l',6:'o'}[ty[i]]
        for y in range(H):
            for x in range(W):
                if rows[y][x]=='R':
                    if (x,y) in tw: o,t=tw[x,y]; G[y][x]='PMD'[t-1] if o else 'pmd'[t-1]
                    else:
                        c=[0,0,0]
                        for a in range(-2,3):
                            for e in range(-2,3):
                                if a or e: c[col.get((x+a,y+e),0)]+=1
                        G[y][x]='R' if c[2]==0 else str(min(9,c[2])); fr.append(((x,y),c[1],c[2]))
        print('%s round %d: towers %d : %d, free ruins %d'%(os.path.basename(f)[:20],r,sum(o for o,_ in tw.values()),sum(not o for o,_ in tw.values()),len(fr)))
        for y in range(H-1,-1,-1): print('%3d %s'%(y,''.join(G[y])))
        print('   free (x,y) ours:theirs of 24:',' '.join('%d,%d %d:%d'%(q[0][0],q[0][1],q[1],q[2]) for q in fr))
    for l in open(dump(f),errors='replace'):
        p=l.split()
        if not p: continue
        k=p[0]
        if k=='ROW': rows[int(p[1])]=p[2]
        elif k=='TEAMNAME' and p[2]==team: us=int(p[1])
        elif k=='TYPE': ty[p[1]]=int(p[3]);tm[p[1]]=int(p[2])
        elif k=='T':
            r=int(p[1])
            if r!=cur:
                if cur in RS: show(cur)
                cur=r; now={}
                if r>max(RS): break
            now[p[2]]=(int(p[3]),int(p[4]))
        elif k=='E':
            if p[3]=='SPAWN': ty[p[4]]=int(p[6]);tm[p[4]]=int(p[5])
            elif p[3]=='PAINT': col[int(p[4]),int(p[5])]=1 if tm[p[2]]==us else 2
            elif p[3]=='UNPAINT': col.pop((int(p[4]),int(p[5])),None)
