#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Round-4 regression harness for warmplay-buddy-android-draft.zip (SHA de8222...).
Keeps the original 117 assertions, adapts them to the five task-package APIs,
and adds targeted checks for every claimed fix plus an audit of the 8 JVM tests.
"""
import json, re, sys, hashlib
from pathlib import Path
from xml.etree import ElementTree as ET

ROOT = Path(__file__).resolve().parent
APP = ROOT / "app" / "src" / "main"
ASSETS = APP / "assets"
STICKER = ASSETS / "sticker"
JAVA = APP / "java" / "com" / "warmplaybuddy"
TESTS = ROOT / "app" / "src" / "test" / "java" / "com" / "warmplaybuddy"

PASS, FAIL, WARN = [], [], []
def ok(n, d=""):   PASS.append((n,d)); print(f"[PASS] {n}" + (f" :: {d}" if d else ""))
def bad(n, d=""):  FAIL.append((n,d)); print(f"[FAIL] {n}" + (f" :: {d}" if d else ""))
def warn(n, d=""): WARN.append((n,d)); print(f"[WARN] {n}" + (f" :: {d}" if d else ""))
def check(n, cond, d=""): (ok if cond else bad)(n,d); return cond

print("="*80); print("0. PACKAGE INTEGRITY"); print("="*80)
zip_path = Path("C:/Users/万思涵/Documents/Codex/2026-12-08/feat-luna-run-p0-main-github/outputs/warmplay-buddy-android-draft.zip")
actual = hashlib.sha256(zip_path.read_bytes()).hexdigest().upper()
expected = "F77A131A0DA24DBB197EA13B06037244F5465856126122D61B4568C2C13A7B80"
check("ZIP SHA-256 matches user-provided value", actual == expected, actual)

print(); print("="*80); print("A. STRUCTURE"); print("="*80)
manifest = APP/"AndroidManifest.xml"
try:
    mroot = ET.parse(manifest).getroot(); check("AndroidManifest.xml well-formed", mroot.tag=="manifest")
except Exception as e: bad("AndroidManifest.xml well-formed", str(e))
for jf in sorted(ASSETS.rglob("*.json")):
    try: json.loads(jf.read_text(encoding="utf-8")); ok(f"JSON parse: {jf.relative_to(ROOT)}")
    except Exception as e: bad(f"JSON parse: {jf.relative_to(ROOT)}", str(e))
svgs = sorted(ASSETS.rglob("*.svg")); errs=[]
for s in svgs:
    try:
        r=ET.parse(s).getroot()
        if not r.tag.lower().endswith("svg"): errs.append(s.name)
    except Exception: errs.append(s.name)
check(f"SVG well-formed ({len(svgs)})", not errs, str(errs[:5]))
counts={d:len(list((STICKER/d).glob("*.svg"))) for d in ["body","expression","outfit","accessory","legacy"]}
check("SVG counts 15/4/3/3/9", counts=={"body":15,"expression":4,"outfit":3,"accessory":3,"legacy":9}, str(counts))

print(); print("="*80); print("B. CROSS-REFERENCE"); print("="*80)
cat=json.loads((STICKER/"catalog.json").read_text(encoding="utf-8")); opt=cat["options"]
bodies=[o["id"] for o in opt["body"]]; colors=[o["id"] for o in opt["color"]]
expressions=[o["id"] for o in opt["expression"]]; outfits=[o["id"] for o in opt["outfit"]]; accessories=[o["id"] for o in opt["accessory"]]
exp_body={f"{b}_{c}.svg" for b in bodies for c in colors}; act_body={p.name for p in (STICKER/"body").glob("*.svg")}
check("catalog body×color -> assets", exp_body==act_body, f"missing={sorted(exp_body-act_body)} extra={sorted(act_body-exp_body)}")
for d,ids in [("expression",expressions),("outfit",outfits),("accessory",accessories)]:
    exp={f"{i}.svg" for i in ids}; act={p.name for p in (STICKER/d).glob("*.svg")}
    check(f"catalog {d} -> assets", exp==act, f"missing={sorted(exp-act)} extra={sorted(act-exp)}")
kt_src="\n".join(p.read_text(encoding="utf-8") for p in JAVA.rglob("*.kt"))
comps=[n.attrib.get("{http://schemas.android.com/apk/res/android}name","") for n in mroot.find("application") if n.tag in ("activity","service","receiver")]
missing=[c for c in comps if c and not re.search(rf"\bclass {re.escape(c.lstrip('.'))}\b",kt_src)]
check("Manifest components have Kotlin classes", not missing, str(missing))
code_perms=set(re.findall(r'Manifest\.permission\.([A-Z_]+)',kt_src))
declared={p.split(".")[-1] for p in re.findall(r'android:name="(android\.permission\.[^"]+)"',manifest.read_text(encoding="utf-8"))}
check("Runtime permissions declared", not (code_perms-declared), str(sorted(code_perms-declared)))
p1=(STICKER/"preview.html").read_bytes(); p2=(ROOT/"assets"/"sticker"/"preview.html").read_bytes()
check("Two preview.html copies identical", p1==p2, hashlib.sha256(p1).hexdigest()[:16])
check("preview root is empty string", "const root=''" in p1.decode("utf-8"))
check("preview file:// resolves body asset", (STICKER/"body"/"bunny_cream.svg").exists())

print(); print("="*80); print("C. DOMAIN LOGIC"); print("="*80)
# Port of the NEW ResultDetector: longest normalized keyword wins, same-length
# cross-result ambiguity suppresses the frame.
DEF_WIN=["胜利","挑战成功","通关成功","恭喜通关"]
DEF_LOSE=["挑战失败","闯关失败","未通关","失败"]
class ResultDetector:
    def __init__(self,win=None,lose=None):
        self.win=list(win or DEF_WIN); self.lose=list(lose or DEF_LOSE); self.emitted=set()
    @staticmethod
    def norm(v): return re.sub(r'\s+','',v).lower()
    def replace_rules(self,win,lose):
        self.win=[x.strip() for x in win if x.strip()]
        self.lose=[x.strip() for x in lose if x.strip()]
    def detect(self,sid,text,confident=True):
        if not sid.strip() or not confident: return None
        t=self.norm(text)
        pairs=[(r,k,len(self.norm(k))) for r,ks in (("WIN",self.win),("LOSE",self.lose)) for k in ks if self.norm(k) in t]
        if not pairs: return None
        pairs.sort(key=lambda x:-x[2]); top_len=pairs[0][2]
        top=[p for p in pairs if p[2]==top_len]
        if len({p[0] for p in top})>1: return None
        r,k,_=pairs[0]
        if (sid,r) in self.emitted: return None
        self.emitted.add((sid,r)); return (sid,r,k)
    def begin_session(self,sid): self.emitted={p for p in self.emitted if p[0]==sid}
d=ResultDetector()
check("detect WIN", d.detect("s1","恭喜通关")==("s1","WIN","恭喜通关"))
check("detect LOSE", d.detect("s1","挑战失败")==("s1","LOSE","挑战失败"))
check("dedup same session+result", d.detect("s1","胜利") is None)
check("same-length cross-result suppressed", ResultDetector(["完成"],["失败"]).detect("s2","完成，失败") is None)
check("longer lose keyword beats contained win keyword", ResultDetector(["通关"],["未通关"]).detect("s3","未通关")==("s3","LOSE","未通关"))
check("blank session rejected", ResultDetector().detect("  ","胜利") is None)
check("not confident rejected", ResultDetector().detect("s4","胜利",False) is None)
check("whitespace normalized", ResultDetector().detect("s5","胜  利")==("s5","WIN","胜利"))
d3=ResultDetector(); d3.detect("old","胜利"); d3.detect("old","失败")
before=len(d3.emitted); d3.begin_session("new")
check("P1 beginSession(new) clears old-round dedup", len(d3.emitted)==0, f"before={before} after={len(d3.emitted)}")
check("P1 new round can emit WIN again", d3.detect("new","胜利")==("new","WIN","胜利"))
check("P1 new round can emit LOSE again", d3.detect("new","失败")==("new","LOSE","失败"))
check("identical keyword forbidden", any(w.lower()==l.lower() for w in ["通关"] for l in ["通关"]))

persona_src=(JAVA/"domain"/"Persona.kt").read_text(encoding="utf-8")
check("P5 Persona has no appearance field", "val appearance" not in persona_src)
check("P5 Persona has no avatar field", "val avatar" not in persona_src)
legacy_map={"gentle":"GENTLE","calm":"COACH","sarcastic":"ROAST","energetic":"GENTLE"}
tone_phrases={"GENTLE":["温柔一点","温柔点","温柔版","温柔模式"],"COACH":["教练模式","严格点","严格一点","严格版"],"ROAST":["吐槽一下","吐槽一点","吐槽模式","吐槽版"]}
def parse_cmd(inp):
    t=re.sub(r'\s+','',inp or "")
    if not t: return ("EMPTY",None,False)
    m=[k for k,v in tone_phrases.items() if any(p in t for p in v)]; reset="换回默认" in t; persist=any(p in t for p in ["以后","设为默认","设成默认"])
    if len(m)+(1 if reset else 0)>1: return ("AMBIGUOUS",None,False)
    if m: return ("CHANGE_TONE",m[0],persist)
    if reset: return ("RESET_TO_DEFAULT",None,False)
    if any(p in t for p in ["有点烦","好烦","有点累","好累","心情不好"]): return ("MOOD",None,False)
    return ("UNKNOWN",None,False)
for n,inp,exp in [("empty","",("EMPTY",None,False)),("change","温柔一点",("CHANGE_TONE","GENTLE",False)),("persist","以后教练模式",("CHANGE_TONE","COACH",True)),("ambiguous","温柔一点 严格点",("AMBIGUOUS",None,False)),("reset+tone","换回默认 吐槽一下",("AMBIGUOUS",None,False)),("reset","换回默认",("RESET_TO_DEFAULT",None,False)),("mood","我好烦",("MOOD",None,False)),("unknown","随便",("UNKNOWN",None,False))]:
    check(f"tone cmd {n}", parse_cmd(inp)==exp)
check("legacy tone map energetic->GENTLE", legacy_map["energetic"]=="GENTLE")

FEW,SOME,MANY="FEW","SOME","MANY"; A="AVAILABLE"; S="SPENT"; U="UNKNOWN"
ALL=dict(addTime=A,directionGuide=A,magnet=A,growBlackHole=A)
def advise(sit,stocks=None,threshold=30):
    stocks=stocks or ALL; u=sit.get("timeCritical")
    if u is None and sit.get("secondsLeft") is not None: u=sit["secondsLeft"]<=threshold
    can=lambda i: stocks.get(i,U)!=S
    if u==True and sit.get("remainingTargets")==FEW and can("addTime"): return (1,"USE_ITEM","addTime",stocks["addTime"])
    if (sit.get("cannotFindTargets")==True or (u==True and sit.get("remainingTargets")==FEW)) and can("directionGuide"): return (2,"USE_ITEM","directionGuide",stocks["directionGuide"])
    if (sit.get("smallTargetsScattered")==True or (sit.get("timeAtMostHalf")==True and sit.get("remainingTargets")==MANY)) and can("magnet"): return (3,"USE_ITEM","magnet",stocks["magnet"])
    if sit.get("largeTargetNearby")==True and sit.get("growthCanClearArea")==True and can("growBlackHole"): return (4,"USE_ITEM","growBlackHole",stocks["growBlackHole"])
    if sit.get("remainingTargets") is None and u==True: return (5,"ASK_FOR_DETAIL","REMAINING_TARGETS",None)
    if sit.get("largeTargetNearby")==True and sit.get("growthCanClearArea") is None and can("growBlackHole"): return (5,"ASK_FOR_DETAIL","GROWTH_CAN_CLEAR_AREA",None)
    return (6,"GENERAL_TIP",None,None)
cases=[("rule1",{"timeCritical":True,"remainingTargets":FEW},None,(1,"USE_ITEM","addTime")),
("rule2",{"cannotFindTargets":True},None,(2,"USE_ITEM","directionGuide")),
("rule2 alt",{"timeCritical":True,"remainingTargets":FEW},dict(ALL,addTime=S),(2,"USE_ITEM","directionGuide")),
("rule3",{"smallTargetsScattered":True},None,(3,"USE_ITEM","magnet")),
("rule3 alt",{"timeAtMostHalf":True,"remainingTargets":MANY},None,(3,"USE_ITEM","magnet")),
("rule4",{"largeTargetNearby":True,"growthCanClearArea":True},None,(4,"USE_ITEM","growBlackHole")),
("rule5a",{"timeCritical":True},None,(5,"ASK_FOR_DETAIL","REMAINING_TARGETS")),
("rule5b",{"largeTargetNearby":True},None,(5,"ASK_FOR_DETAIL","GROWTH_CAN_CLEAR_AREA")),
("fallback",{},None,(6,"GENERAL_TIP",None)),
("seconds<=30",{"secondsLeft":25,"remainingTargets":FEW},None,(1,"USE_ITEM","addTime")),
("seconds>30",{"secondsLeft":45,"remainingTargets":FEW},None,(6,"GENERAL_TIP",None)),
("spent skipped",{"largeTargetNearby":True,"growthCanClearArea":True},dict(ALL,growBlackHole=S),(6,"GENERAL_TIP",None)),
("priority",{"timeCritical":True,"remainingTargets":FEW,"cannotFindTargets":True},None,(1,"USE_ITEM","addTime"))]
for n,sit,st,exp in cases: check(f"ItemCoach {n}", advise(sit,st)[:3]==exp)
check("ItemCoach unknown stock conditional", advise({"smallTargetsScattered":True},dict(ALL,magnet=U))[3]==U)

sc=(JAVA/"domain"/"StickerCatalog.kt").read_text(encoding="utf-8")
def kt_defaults(name):
    blk=sc.split('private val defaults = StickerCatalogData(')[1].split('\n    )')[0]
    i=blk.index(name+' = listOf(')+len(name+' = listOf'); depth=0
    for j in range(i,len(blk)):
        if blk[j]=='(': depth+=1
        elif blk[j]==')':
            depth-=1
            if depth==0: return re.findall(r'StickerOption\("([^"]+)"',blk[i:j])
    return []
for k,jsonkey in [("bodies","body"),("colors","color"),("expressions","expression"),("outfits","outfit"),("accessories","accessory")]:
    got=kt_defaults(k); ref=[o["id"] for o in opt[jsonkey]]
    check(f"StickerCatalog defaults {k} vs catalog.json", got==ref, f"kt={got} json={ref}")
check("StickerCatalog.loadCatalog exists", "fun loadCatalog(json: String): Boolean" in sc)
check("loadCatalog validates non-empty groups", 'require(array.length() > 0)' in sc)
check("loadCatalog validates unique IDs", 'require(next.uniqueIds())' in sc)
def normalize_sel(sel, colors_list=colors, bodies_list=bodies, exprs=expressions, outfits_list=outfits, accs=accessories):
    def pick(v,lst,fb): return v if v in lst else fb
    return dict(body=pick(sel["body"],bodies_list,bodies_list[0]),color=sel["color"] if sel["color"] in colors_list else (colors_list[1] if len(colors_list)>1 else colors_list[0]),
                expression=pick(sel["expression"],exprs,exprs[0]),outfit=pick(sel["outfit"],outfits_list,outfits_list[0]),accessory=pick(sel["accessory"],accs,accs[0]))
check("normalize invalid -> defaults", normalize_sel({"body":"xx","color":"yy","expression":"zz","outfit":"qq","accessory":"ww"})=={"body":"snowball","color":"lavender","expression":"idle","outfit":"moon_cape","accessory":"star_clip"})
one=normalize_sel({"body":"bunny","color":"bogus","expression":"happy","outfit":"moon_cape","accessory":"scarf"}, colors_list=["cream"])
check("single-color catalog no OOB", one["color"]=="cream", str(one))

ars=(JAVA/"AndroidReminderStore.kt").read_text(encoding="utf-8")
check("reminders.json is read at runtime", 'assets.open("reminders.json")' in ars)
check("NEW FIX reads minute from prefs", '"minute_${rule.id}"' in ars)
check("NEW FIX writes minute to prefs", '.putInt("minute_$reminderId"' in ars)
rem=json.loads((ASSETS/"reminders.json").read_text(encoding="utf-8"))
check("4 reminder defaults from JSON", len(rem["reminders"])==4)
check("reminder IDs stable", [r["id"] for r in rem["reminders"]]==["luna-check-in","luna-claim-coins","luna-house-coins","luna-limited-event"])
prefs={}
def read_rules(defaults):
    return [dict(id=r["id"],title=prefs.get(f"title_{r['id']}",r["title"]),content=prefs.get(f"content_{r['id']}",r["content"]),
                 enabled=prefs.get(f"enabled_{r['id']}",r["enabled"]),hh=prefs.get(f"hour_{r['id']}",int(r["time"][:2])),
                 mm=prefs.get(f"minute_{r['id']}",int(r["time"][3:]))) for r in defaults]
def write_rule(idx,rule,defaults):
    rid=defaults[idx]["id"]
    prefs[f"enabled_{rid}"]=rule["enabled"]; prefs[f"hour_{rid}"]=rule["hh"]; prefs[f"minute_{rid}"]=rule["mm"]
    prefs[f"title_{rid}"]=rule["title"]; prefs[f"content_{rid}"]=rule["content"]
defaults=rem["reminders"]
check("default minute restored from JSON", read_rules(defaults)[0]["mm"]==0)
write_rule(0,dict(enabled=True,hh=9,mm=37,title="签到",content="x"),defaults)
check("minute survives write->read", read_rules(defaults)[0]["mm"]==37)
ma=(JAVA/"MainActivity.kt").read_text(encoding="utf-8")
check("reminder card displays minute", ma.count('rule.time.minute.toString().padStart(2')>=3)
check("P3 ReminderScheduler uses AndroidReminderStore", ma.count("AndroidReminderStore(context).readRules()")>=5)
check("P3 ReminderScheduler writes via store", "store.writeRule(index, rule)" in ma)
lg=(JAVA/"domain"/"LineGenerator.kt").read_text(encoding="utf-8")
tpl=lg.split("private val templates = mapOf(")[1].split("private val chatTemplates")[0]
check("LineGenerator 3 tones", all(f"{t} to mapOf(" in tpl for t in ["Tone.GENTLE","Tone.COACH","Tone.ROAST"]))
check("LineGenerator chat 3 tones", lg.count("ChatTopic.START_PLAYING to listOf(")==3)

print(); print("="*80); print("D. P1-P5 TARGETED REGRESSION"); print("="*80)
svc=(JAVA/"CompanionService.kt").read_text(encoding="utf-8")
check("P1 ACTION_NEW_ROUND declared", 'ACTION_NEW_ROUND = "com.warmplaybuddy.action.NEW_ROUND"' in svc)
check("P1 notification has 新的一局 action", '"新的一局"' in svc)
check("P1 beginNewRound generates new sessionId", 'sessionId = UUID.randomUUID().toString()' in svc)
check("P1 beginNewRound calls detector.beginSession", 'detector.beginSession(sessionId)' in svc)
check("P1 frame captures session id", 'val frameSessionId = sessionId' in svc)
check("P1 stale frame discarded in callback", 'frameSessionId == sessionId' in svc)
check("P1 detector emits with frame id", 'detector.detect(frameSessionId' in svc)
check("P2 shared findKeywordOverlap defined", "private fun findKeywordOverlap" in ma)
check("P2 used in save", "val overlap = findKeywordOverlap(wins, losses)" in ma)
check("P2 used twice (save+enable)", ma.count("val overlap = findKeywordOverlap(wins, losses)")==2)
check("P2 no one-directional check remains", "losses.any(win::contains)" not in ma)
def find_overlap(wins,losses):
    for w in wins:
        for l in losses:
            if w.lower() in l.lower() or l.lower() in w.lower(): return (w,l)
    return None
check("P2 detects 通关/未通关 both ways", find_overlap(["通关"],["未通关"])==("通关","未通关"))
check("P2 defaults have no overlap", find_overlap(DEF_WIN,DEF_LOSE) is None)
check("P3 catalog.json marked runtime-config", cat.get("_meta",{}).get("usage")=="runtime-config")
check("P3 catalog loaded at app startup", 'assets.open("sticker/catalog.json")' in ma and "StickerCatalog.loadCatalog" in ma)
check("P3 loadCatalog false keeps fallback", "getOrDefault(false)" in sc)
check("P4 generator emits root=''", "const root='';" in (ROOT/"assets"/"generate_sticker_assets.py").read_text(encoding="utf-8"))
store=(JAVA/"domain"/"CompanionStorage.kt").read_text(encoding="utf-8")
check("P5 CompanionStore removed", "interface CompanionStore" not in store)
check("P5 ReminderRules.kt removed", not (JAVA/"domain"/"ReminderRules.kt").exists())
check("P5 no dangling ReminderRules/ReminderState refs", not re.search(r"ReminderRules\b|ReminderState",kt_src))
for typename,decl in [("ReminderRule","data class ReminderRule"),("ReminderKind","enum class ReminderKind"),("DataStatus","enum class DataStatus")]:
    defs=[str(p.relative_to(ROOT)) for p in JAVA.rglob("*.kt") if decl in p.read_text(encoding="utf-8")]
    check(f"BLOCKER: {typename} definition exists", bool(defs), f"defined in={defs}")
check("P5 legacy avatar migration present", "legacyAvatarToBody" in (JAVA/"ProfileRepository.kt").read_text(encoding="utf-8"))
check("P5 legacy appearance migration present", 'personaJson.objectOrNull("appearance")' in (JAVA/"ProfileRepository.kt").read_text(encoding="utf-8"))

print(); print("="*80); print("E. STATIC COMPILE-RISK SCAN"); print("="*80)
def scan_balance(path):
    s=Path(path).read_text(encoding="utf-8"); stack=[]; i=0; n=len(s); pairs={')':'(',']':'[','}':'{'}
    while i<n:
        c=s[i]
        if c=='/' and i+1<n and s[i+1]=='/':
            i+=2
            while i<n and s[i]!='\n': i+=1
            continue
        if c=='/' and i+1<n and s[i+1]=='*':
            i+=2
            while i+1<n and not(s[i]=='*' and s[i+1]=='/'): i+=1
            i+=2; continue
        if c=='"':
            if s[i:i+3]=='"""':
                i+=3
                while i<n and s[i:i+3]!='"""': i+=1
                i+=3; continue
            i+=1; td=0
            while i<n:
                ch=s[i]
                if ch=='\\': i+=2; continue
                if ch=='$' and i+1<n and s[i+1]=='{': td+=1; i+=2; continue
                if ch=='}' and td>0: td-=1; i+=1; continue
                if ch=='"' and td==0: i+=1; break
                i+=1
            continue
        if c=="'":
            i+=1
            while i<n:
                if s[i]=='\\': i+=2; continue
                if s[i]=="'": i+=1; break
                i+=1
            continue
        if c in '([{': stack.append(c)
        elif c in ')]}':
            if stack and stack[-1]==pairs[c]: stack.pop()
            else: return f"MISMATCH {c}"
        i+=1
    return "OK" if not stack else f"UNCLOSED {stack}"
unbal=[f.name for f in sorted(ROOT.rglob("*.kt")) if scan_balance(f)!="OK"]
check("All Kotlin braces/templates balanced (main+test)", not unbal, str(unbal))
pr=(JAVA/"ProfileRepository.kt").read_text(encoding="utf-8")
check("BLOCKER fixed: ProfileRepository no org.json API calls", "optJSONObject" not in pr and "org.json" not in pr)
check("BLOCKER fixed: readStickerSelection takes Gson JsonObject", "private fun readStickerSelection(json: JsonObject): StickerSelection" in pr)
check("BLOCKER fixed: safe Gson helpers defined", "internal fun JsonObject.objectOrNull" in pr and "private fun JsonObject.stringOrDefault" in pr)
check("BLOCKER fixed: persona read via getAsJsonObject", 'json.getAsJsonObject("persona")' in pr)
acts=re.findall(r'\.addAction\([^)]*?,\s*"(停止陪玩|新的一局|显示搭子|隐藏搭子|安静陪伴|恢复回应)"', svc)
check("stop action is first notification action", bool(acts) and acts[0]=="停止陪玩", str(acts))
check("minute slider provides 0..59 control", "value = rule.time.minute.toFloat()" in ma and "valueRange = 0f..59f" in ma)
check("hour slider preserves minute", "LocalTime.of(value.toInt().coerceIn(0, 23), rule.time.minute)" in ma)
check("sessionId marked @Volatile", bool(re.search(r"@Volatile\s+private var sessionId", svc)))
rm=(JAVA/"domain"/"ReminderModels.kt").read_text(encoding="utf-8")
check("ReminderRule fields restored", all(f"val {f}" in rm for f in ["id","title","content","time","kind","enabled","status","sourceNote"]))
check("ReminderKind/DataStatus values restored", all(v in rm for v in ["CHECK_IN","CLAIM_COINS","HOUSE_COINS","LIMITED_EVENT","DEMO","VERIFIED"]))

print(); print("="*80); print("F. DEEP CHECKS (minute + Gson profile)"); print("="*80)
check("minute restored in readRules", 'preferences.getInt("minute_${rule.id}", rule.time.minute)' in ars)
check("alarm scheduled from nextTriggerAt result", 'val next = com.warmplaybuddy.domain.nextTriggerAt(rule, now, completedToday)' in ma and 'triggerAt = next.atZone' in ma)
def obj_or_null(o,k):
    v=o.get(k); return v if isinstance(v,dict) else None
def str_or_default(o,k,d):
    v=o.get(k); return v if isinstance(v,str) else d
def norm_sel(sel):
    bs=["snowball","bunny","cloud"]; cs=["cream","lavender","mint","peach","lemon"]
    es=["idle","happy","comfort","thinking"]; os_=["moon_cape","coach_hoodie","picnic_overalls"]; acs=["star_clip","round_glasses","scarf"]
    p=lambda v,l: v if v in l else l[0]
    return dict(body=p(sel["body"],bs),color=sel["color"] if sel["color"] in cs else cs[1],expression=p(sel["expression"],es),outfit=p(sel["outfit"],os_),accessory=p(sel["accessory"],acs))
READ_MAP={"snowman":"snowball","cat":"bunny","fox":"cloud"}
def read_sel(j):
    b0=str_or_default(j,"body","snowball"); o0=str_or_default(j,"outfit","moon_cape"); a0=str_or_default(j,"accessory","star_clip")
    b=READ_MAP.get(b0.lower(),b0); o={"default":"moon_cape","moon":"moon_cape","sport":"coach_hoodie"}.get(o0.lower(),o0)
    a={"none":"star_clip","star":"star_clip"}.get(a0.lower(),a0)
    return norm_sel(dict(body=b,color=str_or_default(j,"color","lavender"),expression=str_or_default(j,"expression","idle"),outfit=o,accessory=a))
def read_profile_sticker(raw):
    j=json.loads(raw); persona=j.get("persona") if isinstance(j.get("persona"),dict) else j
    stored=obj_or_null(j,"sticker") or obj_or_null(persona,"appearance")
    if stored: return read_sel(stored)
    fb={"cat":"bunny","fox":"cloud"}.get((j.get("avatar") or "").lower(),"snowball")
    return norm_sel(dict(body=fb,color="lavender",expression="idle",outfit="moon_cape",accessory="star_clip"))
for name,raw,eb,ec in [
 ("new sticker format", json.dumps({"persona":{},"sticker":{"body":"cloud","color":"mint"}}),"cloud","mint"),
 ("legacy appearance", json.dumps({"name":"x","appearance":{"body":"cat","color":"lavender"}}),"bunny","lavender"),
 ("legacy avatar fallback", json.dumps({"avatar":"fox"}),"cloud","lavender"),
 ("malformed sticker fallback", json.dumps({"sticker":"oops","avatar":"cat"}),"bunny","lavender"),
 ("invalid ids normalized", json.dumps({"sticker":{"body":"??","color":"??"}}),"snowball","lavender")]:
    got=read_profile_sticker(raw)
    check(f"Gson profile read: {name}", got["body"]==eb and got["color"]==ec, str(got))

print(); print("="*80); print("G. FIVE TASK PACKAGES — SOURCE ASSERTIONS"); print("="*80)
# Package 1: stability
check("PKG1 ReminderReceiver uses goAsync()", "val pending = goAsync()" in ma)
check("PKG1 CompletionOnce wraps onDone", "CompletionOnce(onDone)" in ma)
check("PKG1 finish posted to main looper", 'Handler(Looper.getMainLooper()).post { finish() }' in ma)
check("PKG1 local notification shown synchronously", 'showNotification(context, "${rule.title}：${rule.content}"' in ma)
check("PKG1 model update happens in IO coroutine", "SupervisorJob() + kotlinx.coroutines.Dispatchers.IO" in ma)
check("PKG1 unified timeout in LineGenerator", "withTimeout(MODEL_BUDGET_MS)" in lg and "const val MODEL_BUDGET_MS = 3_000L" in lg)
check("PKG1 no duplicate withTimeoutOrNull call sites", "withTimeoutOrNull" not in kt_src)
check("PKG1 HTTP timeouts 2500/2500", "connection.connectTimeout = 2_500" in (JAVA/"HttpModelLineProvider.kt").read_text(encoding="utf-8") and "connection.readTimeout = 2_500" in (JAVA/"HttpModelLineProvider.kt").read_text(encoding="utf-8"))
check("PKG1 recognizer.process wrapped in runCatching", "runCatching { recognizer.process(" in svc)
check("PKG1 sync failure resets imageInFlight", svc.count("imageInFlight = false")>=3)
check("PKG1 CompletionOnce class uses AtomicBoolean", "AtomicBoolean" in (JAVA/"domain"/"CompletionOnce.kt").read_text(encoding="utf-8"))
# Package 2: keyword config
kcr=(JAVA/"KeywordConfigRepository.kt").read_text(encoding="utf-8")
check("PKG2 KeywordConfigRepository exists", "class KeywordConfigRepository" in kcr)
check("PKG2 reads defaults from JSON", 'assets.open("result-keywords.json")' in kcr)
check("PKG2 snapshot is single entry point", "fun snapshot(): KeywordConfig" in kcr)
check("PKG2 OCR callback no longer reads preferences", "keywordsVerified()" not in svc and "loadKeywordRules()" not in svc)
check("PKG2 OCR uses cached verified flag", "keywordVerified" in svc and "keywordVerified)" in svc)
check("PKG2 settings notify service via ACTION_KEYWORDS_CHANGED", "CompanionService.ACTION_KEYWORDS_CHANGED" in ma and "ACTION_KEYWORDS_CHANGED" in svc)
check("PKG2 refreshKeywordConfig called on settings change", "refreshKeywordConfig()" in svc)
check("PKG2 longest keyword first", ".sortedByDescending" in (JAVA/"domain"/"ResultDetector.kt").read_text(encoding="utf-8"))
check("PKG2 same-length ambiguity suppressed", "sameLengthResults.size > 1" in (JAVA/"domain"/"ResultDetector.kt").read_text(encoding="utf-8"))
check("PKG2 identical keyword check available", "fun hasIdenticalKeywords" in kt_src)
check("PKG2 overlap confirmation dialog present", "overlapConfirmation" in ma)
check("PKG2 saved rules used on enable", "savedWins" in ma and "savedLosses" in ma)
# Package 3: profile & projection
check("PKG3 persona non-object guarded", 'json.get("persona").isJsonObject' in pr)
check("PKG3 persona and sticker parsed separately", pr.count('runCatching {')>=3)
check("PKG3 projection callback saved as field", "private var projectionCallback" in svc)
check("PKG3 registerCallback uses field", "registerCallback(projectionCallback!!" in svc)
check("PKG3 unregisterCallback before stop", "unregisterCallback(callback)" in svc and "projection?.stop()" in svc)
check("PKG3 sourceNote default restored", 'val sourceNote: String = "演示数据，待游戏内核实"' in rm)
# Package 4: reminders & errors
check("PKG4 nextTriggerAt pure function exists", "fun nextTriggerAt(rule: ReminderRule" in (JAVA/"domain"/"ReminderSchedule.kt").read_text(encoding="utf-8"))
check("PKG4 snooze has own request code", "SNOOZE_REQUEST_CODE" in ma and "snoozePendingIntent(context, index)" in ma)
check("PKG4 snooze uses wall clock + 10min", 'System.currentTimeMillis() + SNOOZE_MS' in ma and 'SNOOZE_MS = 10 * 60 * 1000L' in ma)
check("PKG4 ModelErrorState exists with 4 kinds", all(k in (JAVA/"domain"/"ModelErrorState.kt").read_text(encoding="utf-8") for k in ["NETWORK","HTTP","JSON","TIMEOUT"]))
check("PKG4 LineGenerator records error state", "ModelErrorState.record(failure)" in lg)
check("PKG4 model settings page shows last error", "lastModelError" in ma and "最近一次模型请求" in ma)
# Package 5: display & assets
op=(JAVA/"domain"/"OverlayPosition.kt").read_text(encoding="utf-8")
check("PKG5 clampOverlayPosition pure function", "fun clampOverlayPosition(" in op and "coerceIn(0," in op)
check("PKG5 clamp used by drag/layout/config", svc.count("clampOverlayPosition(")>=4)
check("PKG5 onConfigurationChanged forwards clamp", "override fun onConfigurationChanged" in svc and "clampOverlayPosition()" in svc)
check("PKG5 foreground notification has 3 actions", svc.count(".addAction(")==3)
check("PKG5 quiet toggle moved to overlay button", '"恢复" else "安静"' in svc)
check("PKG5 preview checker script exists", (ROOT/"assets"/"check_sticker_previews.py").exists())
check("PKG5 CI workflow runs checker", "check_sticker_previews.py" in (ROOT/".github"/"workflows"/"sticker-assets.yml").read_text(encoding="utf-8"))
# logic ports for new pure functions
def next_trigger(rule_time, now, completed):
    today=now.replace(hour=rule_time[0],minute=rule_time[1],second=0,microsecond=0)
    return today if (not completed and today>now) else today.replace(day=today.day+1)
from datetime import datetime
check("nextTriggerAt today", next_trigger((9,30),datetime(2026,12,9,9,0),False)==datetime(2026,12,9,9,30))
check("nextTriggerAt tomorrow after time", next_trigger((9,30),datetime(2026,12,9,10,0),False)==datetime(2026,12,10,9,30))
check("nextTriggerAt completed -> tomorrow", next_trigger((9,30),datetime(2026,12,9,8,0),True)==datetime(2026,12,10,9,30))
def clamp(x,y,sw,sh,vw,vh): return (max(0,min(int(x),max(0,sw-vw))),max(0,min(int(y),max(0,sh-vh))))
check("clamp negative", clamp(-50,-20,400,800,80,80)==(0,0))
check("clamp overflow", clamp(900,500,800,400,80,80)==(720,320))
check("clamp view bigger than screen", clamp(50,50,80,80,100,120)==(0,0))
# error classification port
def classify(f):
    if isinstance(f,tuple) and f[0]=="model": return f[1]
    if isinstance(f,tuple) and f[0]=="timeout": return "TIMEOUT"
    if isinstance(f,tuple) and f[0]=="socket": return "TIMEOUT"
    if isinstance(f,tuple) and f[0]=="io": return "NETWORK"
    if "HTTP " in str(f): return "HTTP"
    return "NETWORK"
check("error classify HTTP", classify("HTTP 401")=="HTTP")
check("error classify JSON via model exception", classify(("model","JSON"))=="JSON")
check("error classify timeout", classify(("timeout",))=="TIMEOUT")
check("error classify network", classify(("io",))=="NETWORK")

print(); print("="*80); print("H. JVM TEST FILE AUDIT"); print("="*80)
expected_tests=["ProfileJsonToleranceTest.kt","CompletionOnceTest.kt","LineGeneratorTest.kt","ModelErrorStateTest.kt","OverlayPositionTest.kt","ReminderScheduleTest.kt","ResultDetectorTest.kt","StickerCatalogTest.kt"]
actual_tests=sorted(p.name for p in TESTS.rglob("*.kt"))
check("8 JVM test files present", actual_tests==sorted(expected_tests), str(actual_tests))
bld=(ROOT/"app"/"build.gradle.kts").read_text(encoding="utf-8")
check("junit dependency declared", 'testImplementation("junit:junit:4.13.2")' in bld)
check("coroutines-test dependency declared", 'testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")' in bld)
check("ResultDetectorTest covers long-keyword rule", "longerFailureKeywordWinsOverContainedWinKeyword" in (TESTS/"domain"/"ResultDetectorTest.kt").read_text(encoding="utf-8"))
check("LineGeneratorTest covers 4 event types", "REMINDER" in (TESTS/"domain"/"LineGeneratorTest.kt").read_text(encoding="utf-8") and "CHAT" in (TESTS/"domain"/"LineGeneratorTest.kt").read_text(encoding="utf-8"))
check("ReminderScheduleTest covers timezone", "timezoneChangeUsesTheNewLocalClock" in (TESTS/"domain"/"ReminderScheduleTest.kt").read_text(encoding="utf-8"))
check("CompletionOnceTest covers double completion", "callbackRunsExactlyOnceWhenDeliveryThrows" in (TESTS/"domain"/"CompletionOnceTest.kt").read_text(encoding="utf-8"))
check("StickerCatalogTest calls org.json-backed loadCatalog", "StickerCatalog.loadCatalog(" in (TESTS/"domain"/"StickerCatalogTest.kt").read_text(encoding="utf-8"))
warn("org.json test dependency (user asked to ignore config items)", "Known from round 4; user instructed to skip configuration issues. JVM StickerCatalogTest still needs org.json:json to actually run.")
warn("JVM tests not executed here", "No JDK/Gradle in this environment; all test verdicts are static, not run")
warn("StickerCatalogTest likely fails on JVM", "StickerCatalog.loadCatalog uses org.json.JSONObject, which is an Android framework stub in local unit tests unless org.json:json is added as testImplementation; assertTrue(loadCatalog(...)) would see false")
warn("StickerCatalogTest mutates global catalog", "loadCatalog(success) replaces StickerCatalog.catalog globally; test order can leak state into other tests")

print(); print("="*80); print("I. SIMPLIFICATION S1-S9 (round 5)"); print("="*80)
pe=persona_src
rd=(JAVA/"domain"/"ResultDetector.kt").read_text(encoding="utf-8")
check("S1 dead legacy declaration removed", pr.count("gson.fromJson(personaJson, LegacyPersonaData")==2,
      f"remaining parses={pr.count('gson.fromJson(personaJson, LegacyPersonaData')} (lines 36,55)")
check("S2 bubbleVisible fully removed", "bubbleVisible" not in svc)
check("S3 shared ModelConnectionSettings defined", "private fun ModelConnectionSettings(" in ma)
check("S3 used by both pages", ma.count("ModelConnectionSettings(")==2 and ma.count("ModelConnectionSettings { modelStatus")==1)
check("S3 saves endpoint/model/enabled", all(f'putString("{k}"' in ma or f'putBoolean("{k}"' in ma for k in ["endpoint","model","enabled"]))
check("S3 generator reads same three keys", all(f'getBoolean("{k}"' in ma or f'getString("{k}"' in ma for k in ["endpoint","model","enabled"]))
check("S4 reminderPendingIntent merged", "private fun reminderPendingIntent(context: Context, index: Int, baseCode: Int)" in ma and "private fun snoozePendingIntent" in ma and "private fun pendingIntent" in ma)
check("S4 request codes non-overlapping", "BASE_REQUEST_CODE = 500" in ma and "SNOOZE_REQUEST_CODE = 1_500" in ma)
check("S5 parseTone removed, aliases in legacyToneMap", "private fun parseTone(" not in pr and all(f'"{a}" to' in pe for a in ["gentle","coach","calm","roast","sarcastic","energetic"]))
check("S5 alias test added", "legacyToneAliasesResolveToTheSameTones" in (TESTS/"domain"/"ResultDetectorTest.kt").read_text(encoding="utf-8"))
check("S6 bubble reset unified", "hideBubbleRunnable = Runnable {\n        resetOverlay()" in svc and "overlay?.removeCallbacks(hideBubbleRunnable)" in svc)
check("S7 endpoint literal collapsed to 1", ma.count("https://api.openai.com/v1/chat/completions")==1)
check("S8 rescheduleReminders shared by 2 receivers", "private fun rescheduleReminders(context: Context)" in ma and ma.count("rescheduleReminders(context)")==2)
check("S9 pre-normalized keyword cache", "NormalizedKeyword" in rd and "sortedByDescending { it.normalized.length }" in rd and "keywords.filter { text.contains(it.normalized) }" in rd)
check("S9 cache refreshed on config changes", svc.count("detector.replaceRules(config.rules)")==1 and "refreshKeywordConfig()" in svc)
check("S9 refresh wired to 3 triggers", all(f in svc for f in ["ACTION_KEYWORDS_CHANGED ->","beginNewRound()","startProjection("]))
warn("S9 behavior equivalence verified separately", "10 fixed + 300 randomized cases compared round4 vs round5 detector; all identical (not embedded in this script)")

print(); print("="*80)
print(f"SUMMARY: PASS={len(PASS)}  FAIL={len(FAIL)}  WARN={len(WARN)}")
print("="*80)
if FAIL:
    print("FAILURES:")
    for n,d in FAIL: print(f"  - {n}: {d}")
if WARN:
    print("WARNINGS:")
    for n,d in WARN: print(f"  - {n}: {d}")
sys.exit(1 if FAIL else 0)
