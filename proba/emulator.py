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
print(sh('install','-r',sys.argv[1]).strip()); print('Android',sh('shell','getprop','ro.build.version.release').strip(),'API',sh('shell','getprop','ro.build.version.sdk').strip())
sh('shell','settings','put','global','window_animation_scale','0'); sh('shell','cmd','locale','set-app-locales',P,'--locales','pl-PL')
for p in ('FINE','COARSE'): sh('shell','pm','grant',P,f'android.permission.ACCESS_{p}_LOCATION')
sh('shell','settings','put','secure','location_mode','3'); sh('emu','geo','fix','17.0385','51.1079')
print(sh('shell','am','start','-W','-n',f'{P}/.MainActivity').strip()); check('ekran startowy',wait('Znajdź mszę')); shot('1_start')
for _ in range(3): sh('emu','geo','fix','17.0385','51.1079'); time.sleep(1)
check('przycisk lokalizacji',tap('Użyj mojej lokalizacji'))
for _ in range(12): sh('emu','geo','fix','17.0385','51.1079'); time.sleep(1)
r=wait('Najbliższa msza',40); check('lista mszy',r); shot('2_msze'); print(texts()[:22])
if not r: tap('Zamknij'); tap('Wpisz miejscowość'); time.sleep(1); shot('2b')
check('budzik z listy',tap('Przypomnij mi') and any('Ustawić budzik' in t for t in texts())); shot('2c_budzik'); tap('Nie teraz'); check('szczegóły',tap('nne godziny')); shot('3_kosciol'); print(texts()[:22]); check('przypomnienie',tap('Przypomnij mi')); shot('4_przypomnienie'); print(texts()[-8:]); 
check('ustawienie budzika',tap('Ustaw budzik')); time.sleep(2); print('po budziku:',texts()[:8]); shot('4b_budzik'); al=sh('shell','dumpsys','alarm'); print('budzik w systemie:',[l.strip()[:140] for l in al.splitlines() if 'deskclock' in l.lower() and ('Alarm{' in l or 'RTC' in l)][:3])
for _ in range(3):
    if any('Budzik ustawiony' in t for t in texts()): tap('Dobrze'); break
    sh('shell','am','start','-n',f'{P}/.MainActivity'); time.sleep(2)
tap('Wróć')
check('opcje',tap('Opcje')); shot('5_opcje'); check('duże litery',tap('Bardzo duże')); tap('Msze'); time.sleep(1); shot('6_duze'); print('ramka 17:00',[b for t,b in nodes() if t.strip()=='17:00']); tap('Opcje'); tap('Zwykłe'); tap('Msze')
check('niedziela jednym dotknięciem',tap('Niedziela') and wait('Wszystkie msze',15)); shot('7a_niedziela'); tap('Teraz'); wait('Najbliższa msza',15); check('kiedy',tap('Inny dzień')); shot('7_kiedy'); sh('shell','input','keyevent','4'); time.sleep(1); check('wstecz systemowe',any('Najbliższa' in t or 'msza' in t.lower() for t in texts()))
sh('shell','settings','put','system','accelerometer_rotation','0'); sh('shell','settings','put','system','user_rotation','1'); time.sleep(3); shot('8_obrot'); check('po obrocie dalej lista',any('Gdzie' in t for t in texts())); sh('shell','settings','put','system','user_rotation','0'); time.sleep(2)
sh('shell','am','force-stop',P); print('Ponowny start:',*[l for l in sh('shell','am','start','-W','-n',f'{P}/.MainActivity').splitlines() if 'Time' in l]); check('pamięta miejsce',wait('Najbliższa msza'))
print([l.strip() for l in sh('shell','dumpsys','meminfo',P).splitlines() if 'TOTAL PSS' in l or 'Java Heap' in l][:3])
sh('shell','settings','put','system','font_scale','1.3'); time.sleep(3); shot('91_system13'); tap('Opcje'); tap('Bardzo duże'); tap('Msze'); time.sleep(1); shot('92_system13_duze'); tap('Opcje'); tap('Zwykłe'); tap('Msze'); sh('shell','settings','put','system','font_scale','1.0'); time.sleep(2)
sh('shell','am','force-stop',P); sh('shell','am','start','-n',f'{P}/.MainActivity'); wait('Najbliższa msza')
for _ in range(4): sh('shell','input','swipe','500','1500','500','300','200'); time.sleep(1)
check('telewizja',tap('Msza w telewizji')); shot('9_tv'); tap('Wróć')
log=sh('logcat','-d','-b','crash'); check('brak awarii',P not in log and 'FATAL' not in log)
if P in log: print(log[-3000:])
print('RAZEM',sum(ok),'z',len(ok))
def starty(apk,n):
    # Zimny start: czas do pierwszej klatki i czas, po którym widać mszę
    sh('uninstall',P); print(sh('install','-r',apk).strip(),n)
    for p in ('FINE','COARSE'): sh('shell','pm','grant',P,f'android.permission.ACCESS_{p}_LOCATION')
    sh('shell','am','start','-W','-n',f'{P}/.MainActivity'); wait('Znajdź mszę'); sh('emu','geo','fix','17.0385','51.1079'); tap('Użyj mojej lokalizacji')
    for _ in range(8): sh('emu','geo','fix','17.0385','51.1079'); time.sleep(1)
    wait('Najbliższa msza'); T=[]
    for _ in range(12):
        sh('shell','am','force-stop',P); time.sleep(1.5); x=sh('shell','am','start','-W','-n',f'{P}/.MainActivity'); T.append(int(re.search(r'TotalTime: (\d+)',x)[1])); time.sleep(3)
    sh('shell','dumpsys','gfxinfo',P,'reset')
    for _ in range(8): sh('shell','input','swipe','500','1500','500','500','300'); sh('shell','input','swipe','500','500','500','1500','300')
    g=sh('shell','dumpsys','gfxinfo',P); m=sh('shell','dumpsys','meminfo',P)
    print('POMIAR',n,'start ms',sorted(T),'mediana',sorted(T)[6],[l.strip() for l in g.splitlines() if 'percentile' in l and 'gpu' not in l.lower()][:4],[l.strip()[:40] for l in g.splitlines() if 'Janky frames:' in l],[l.strip()[:40] for l in m.splitlines() if 'TOTAL' in l][:1])
starty(sys.argv[2],'debug'); starty(sys.argv[1],'release')
# Położenie poza Polską, jak w świeżym emulatorze
sh('shell','pm','clear',P)
for p in ('FINE','COARSE'): sh('shell','pm','grant',P,f'android.permission.ACCESS_{p}_LOCATION')
for _ in range(3): sh('emu','geo','fix','-122.084','37.422'); time.sleep(1)
sh('shell','am','start','-W','-n',f'{P}/.MainActivity'); wait('Znajdź mszę'); tap('Użyj mojej lokalizacji')
for _ in range(10): sh('emu','geo','fix','-122.084','37.422'); time.sleep(1)
print('ZA GRANICĄ',wait('Jesteś poza Polską',30)); shot('95_zagranica')
import glob,base64,io
from PIL import Image
for f in sorted(glob.glob('out/*.png')):
    try:
        i=Image.open(f).convert('RGB'); i.thumbnail((420,900)); b=io.BytesIO(); i.save(b,'JPEG',quality=72); d=base64.b64encode(b.getvalue()).decode()
        for k in range(0,len(d),4000): print('IMG',f[4:-4],k//4000,d[k:k+4000])
    except Exception as e: print('obraz',f,e)
sys.exit(0)
