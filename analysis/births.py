"""births.py STATES.tsv PKG[,PKG2] SIZES: built so far / alive / died, by type and round, both sides; paint into newborn units a 50-round window"""
import sys, collections
K=('tw','pt','mon','def','sol','spl','mop','chips','ptw','pun','cov','srp','done','pend','inc','lv','bt','lt','bs','bl','bm','ds','dl','dm','ts','tl','tm','ht'); n=len(K)
pk=sys.argv[2].split(','); D=collections.defaultdict(lambda:[0]*(2*n+1))
for l in open(sys.argv[1]):
    p=l.rstrip('\n').split('\t')
    if p[1] not in pk or p[3] not in sys.argv[3]: continue
    r=int(p[7])
    if r%50 or r>500: continue
    v=list(map(float,p[8:])); d=D[p[3],r]
    for i in range(2*n): d[i]+=v[i]
    d[-1]+=1
for k in sorted(D):
    d=D[k]; m=d[-1]; o=[]
    for w,s in (('ours',0),('theirs',n)):
        g=lambda c: d[s+K.index(c)]/m
        o.append('%s sol %.0f/%.0f died %.0f, spl %.0f/%.0f died %.0f, mop %.0f/%.0f died %.0f, chips %.0f, towers %.1f (pt %.1f)'%(w,g('bs'),g('sol'),g('ds'),g('bl'),g('spl'),g('dl'),g('bm'),g('mop'),g('dm'),g('chips'),g('tw'),g('pt')))
    print('%s r%d %d | '%(k[0],k[1],m)+' | '.join(o))
