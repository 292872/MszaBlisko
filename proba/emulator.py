import re,subprocess,time,sys,xml.etree.ElementTree as ET
P='com.example.mszabliskov2'
def sh(*a,b=False):
    r=subprocess.run(['adb',*a],capture_output=True); return r.stdout if b else r.stdout.decode('utf8','replace')
def shot(n): open(f'out/{n}.png','wb').write(sh('exec-out','screencap','-p',b=True))
def nodes():
    for _ in range(4):
        sh('shell','uiautomator','dump','/sdcard/u.xml'); x=sh('shell','cat','/sdcard/u.xml')
        try: return [(n.get('text') or n.get('content-desc') or '',[int(v) for v in re.findall(r'\d+',n.get('bounds'))]) for n in ET.fromstring(x).iter('node')]
        except Exception: time.sleep(1)
    return []
def texts(): return [t.replace('\u00a0',' ') for t,_ in nodes() if t]
def tap(q):
    for t,(a,b,c,d) in nodes():
        if q in t.replace('\u00a0',' '): sh('shell','input','tap',str((a+c)//2),str((b+d)//2)); time.sleep(2.5); return True
    print('BRAK PRZYCISKU',q,texts()[:25]); return False
def wait(q,s=40):
    t=time.time()
    while time.time()-t<s:
        if any(q in x for x in texts()): return round(time.time()-t,1)
        time.sleep(1)
    print('NIE POJAWIŁO SIĘ',q,texts()[:25]); return None
ok=[]
def check(n,v): ok.append(bool(v)); print(('OK   ' if v else 'BŁĄD ')+n, v if v not in (True,False) else '')
print(sh('install','-r',sys.argv[1]).strip()); print('Android',sh('shell','getprop','ro.build.version.release').strip())
for p in ('FINE','COARSE'): sh('shell','pm','grant',P,f'android.permission.ACCESS_{p}_LOCATION')
sh('shell','settings','put','secure','location_mode','3'); sh('shell','am','start','-W','-n',f'{P}/.MainActivity'); wait('Znajdź mszę')
for _ in range(3): sh('emu','geo','fix','-122.084','37.422'); time.sleep(1)
tap('Użyj mojej lokalizacji')
for _ in range(10): sh('emu','geo','fix','-122.084','37.422'); time.sleep(1)
check('poza Polską',wait('Jesteś poza Polską',30)); print(texts()); check('wpisz',tap('Wpisz miejscowość')); print(texts()[:8])
f=[b for t,b in nodes() if 'Miejscowość lub adres' in t]
if f: a,b,c,d=f[0]; sh('shell','input','tap',str((a+c)//2),str((b+d)//2)); time.sleep(1); sh('shell','input','text','Wroclaw'); time.sleep(2)
check('podpowiedź',tap('Wrocław')); check('msze',wait('Najbliższa msza',20)); print('RAZEM',sum(ok),'z',len(ok))
