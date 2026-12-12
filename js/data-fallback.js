// 本文件由 tools/sync-fallbacks.py 根据 data/*.json 生成，请不要手改。
// 作用：file:// 下 fetch 读不到 JSON 时，页面用这份内置演示数据继续运行。
const FALLBACK_DATA = {
  "luna-game-config": {
    "_meta": {
      "version": 1,
      "status": "demo",
      "note": "本文件所有字段都是演示数据或设计假设。道具名称、效果、适用时机、小屋与萌鸭乐园的任务字段，需要在《露娜快跑》实际画面里逐项核实后，才能把 status 改成 verified。"
    },
    "game": {
      "id": "luna-run",
      "name": "露娜快跑",
      "platform": "抖音小游戏",
      "verified": false
    },
    "stages": [
      {
        "id": "open",
        "name": "开局"
      },
      {
        "id": "mid",
        "name": "中段"
      },
      {
        "id": "stuck",
        "name": "卡住"
      },
      {
        "id": "sprint",
        "name": "冲刺"
      }
    ],
    "items": [
      {
        "id": "grow",
        "name": "黑洞变大",
        "status": "pending",
        "note": "名称、效果和使用时机来自产品设计假设，待游戏内验证"
      },
      {
        "id": "magnet",
        "name": "磁铁",
        "status": "pending",
        "note": "同上，待游戏内验证"
      },
      {
        "id": "guide",
        "name": "方向指引",
        "status": "pending",
        "note": "同上，待游戏内验证"
      },
      {
        "id": "time",
        "name": "加时间",
        "status": "pending",
        "note": "同上，待游戏内验证"
      }
    ],
    "thresholds": {
      "urgentSecondsDemo": 30,
      "snoozeMinutes": 10,
      "dailyCapNormal": 2,
      "dailyCapImportant": 3,
      "summaryCap": 1
    },
    "remaining": [
      {
        "id": "few",
        "label": "只差少量"
      },
      {
        "id": "some",
        "label": "还差一些"
      },
      {
        "id": "many",
        "label": "还差很多"
      }
    ],
    "results": [
      {
        "id": "clear",
        "label": "通关"
      },
      {
        "id": "close",
        "label": "差一点"
      },
      {
        "id": "fail",
        "label": "未通关"
      },
      {
        "id": "quit",
        "label": "提前结束"
      }
    ],
    "effects": [
      {
        "id": "helped",
        "label": "帮助通关"
      },
      {
        "id": "nohelp",
        "label": "没明显帮助"
      },
      {
        "id": "missed",
        "label": "没赶上"
      }
    ],
    "goalPresets": [
      "今天先熟悉玩法，跑 3 局",
      "试一条新路线",
      "不赶时间，边跑边记",
      "留着变大道具，等大目标再用"
    ],
    "progressCards": {
      "house": {
        "id": "house",
        "name": "露娜小屋",
        "status": "demo",
        "source": "演示数据，任务与材料字段待游戏内核实",
        "resetNote": "每日项目按本地自然日重置（演示规则，游戏内刷新时间待确认）",
        "items": [
          {
            "id": "house-task",
            "kind": "task",
            "label": "今日任务：整理小屋摆设",
            "target": 1,
            "unit": "项",
            "progress": 0,
            "daily": true
          },
          {
            "id": "house-output",
            "kind": "task",
            "label": "收取每日产出",
            "target": 1,
            "unit": "次",
            "progress": 0,
            "daily": true
          },
          {
            "id": "house-wood",
            "kind": "material",
            "label": "材料：木板（样例）",
            "target": 10,
            "unit": "块",
            "progress": 3,
            "daily": false
          }
        ]
      },
      "duck": {
        "id": "duck",
        "name": "萌鸭乐园",
        "status": "demo",
        "source": "演示数据，互动次数与收集总数待游戏内核实",
        "resetNote": "每日项目按本地自然日重置（演示规则，游戏内刷新时间待确认）",
        "items": [
          {
            "id": "duck-interact",
            "kind": "counter",
            "label": "今日互动次数",
            "target": 5,
            "unit": "次",
            "progress": 2,
            "daily": true
          },
          {
            "id": "duck-collect",
            "kind": "counter",
            "label": "已收集",
            "target": 40,
            "unit": "只",
            "progress": 12,
            "daily": false
          },
          {
            "id": "duck-rare",
            "kind": "note",
            "label": "稀有鸭出现时段",
            "value": null,
            "pendingText": "待确认"
          }
        ]
      }
    }
  },
  "sample-activities": {
    "_meta": {
      "version": 1,
      "status": "demo",
      "note": "活动时间、奖励和名称均为演示数据，不是游戏官方信息。每天按本地日期自动生成当天的活动实例。"
    },
    "rules": [
      {
        "id": "r-checkin",
        "kind": "daily",
        "title": "每日签到",
        "detail": "领取今日签到奖励",
        "reward": "金币×10（演示）",
        "at": "09:00",
        "important": false,
        "source": {
          "status": "demo",
          "label": "演示数据",
          "updated": "2026-12-08"
        }
      },
      {
        "id": "r-coins",
        "kind": "daily",
        "title": "午间领金币",
        "detail": "可领取的金币",
        "reward": "金币×50（演示）",
        "at": "12:00",
        "important": false,
        "source": {
          "status": "demo",
          "label": "演示数据",
          "updated": "2026-12-08"
        }
      },
      {
        "id": "r-limited",
        "kind": "event",
        "title": "限时闯关（演示活动）",
        "detail": "演示用的限时活动",
        "reward": "演示奖励",
        "start": "20:00",
        "end": "22:00",
        "leadStart": 15,
        "leadEnd": 30,
        "notifyStart": true,
        "important": true,
        "source": {
          "status": "demo",
          "label": "演示数据",
          "updated": "2026-12-08"
        }
      },
      {
        "id": "r-exchange",
        "kind": "event",
        "title": "兑换截止（演示）",
        "detail": "演示用的兑换截止时间",
        "reward": "",
        "start": "08:00",
        "end": "23:00",
        "leadStart": 0,
        "leadEnd": 60,
        "notifyStart": false,
        "important": true,
        "source": {
          "status": "pending",
          "label": "待确认",
          "updated": ""
        }
      },
      {
        "id": "r-house",
        "kind": "summary",
        "card": "house",
        "title": "露娜小屋每日汇总",
        "detail": "小屋今日待办",
        "reward": "",
        "at": "10:30",
        "important": false,
        "source": {
          "status": "demo",
          "label": "演示数据",
          "updated": "2026-12-08"
        }
      },
      {
        "id": "r-duck",
        "kind": "summary",
        "card": "duck",
        "title": "萌鸭乐园每日汇总",
        "detail": "乐园今日待办",
        "reward": "",
        "at": "19:00",
        "important": false,
        "source": {
          "status": "demo",
          "label": "演示数据",
          "updated": "2026-12-08"
        }
      }
    ]
  },
  "buddy-dialogue": {
    "_meta": {
      "version": 1,
      "status": "demo",
      "note": "三档语气的话术样例。规则与事实由代码决定，这里只决定措辞。占位符：{item} 道具名，{stage} 阶段名，{call} 称呼（可为空），{title} 提醒名称，{end} 截止时间，{n} 数量，{tone} 语气名。道具时机属于设计假设，待游戏内验证。"
    },
    "reasons": {
      "add_time": "加时间适合末段补救：目标只差少量、时间不多时收益更大；开局或仍差很多时不建议。",
      "guide": "方向指引用来减少搜索和绕路：找不到目标、反复绕圈，或场上只剩少量目标时更有用。",
      "magnet": "磁铁适合小目标分散、来回跑成本高，或时间已过半但目标还差很多的时候。",
      "hold_grow": "开局时黑洞还小，变大道具的收益可能不高；先吃能吞下的小目标，遇到吞不下的大目标再考虑。",
      "grow": "附近有暂时吞不下的大目标，变大后可能能一次清掉一片，这时用变大道具收益更高。",
      "tip": "你填的信息还不足以判断用哪个道具，这里只给一条按阶段的走位或收集提示。",
      "ask": "有一个关键信息还没填，先补上才能给出更准的建议。",
      "basis": "以上只依据你在面板里填写的局势，我没有读取游戏画面或游戏数据，道具规则是待游戏内验证的设计假设，具体怎么操作由你决定。"
    },
    "postTips": {
      "gentle": {
        "earlyUse": "下次{item}可以晚一点再用，等局势更需要的时候。",
        "few": "下次只差一点点的时候，可以把加时间留到最后一段再用，不用着急。",
        "cantFind": "下次找不到目标时，可以先把黑洞养大一点，再考虑方向指引。",
        "scattered": "下次小目标散开的时候，可以试试磁铁，能少跑些来回路。",
        "default": "下次可以先看清还差多少，再决定用哪个道具。"
      },
      "coach": {
        "earlyUse": "{item}晚点用，等真正需要时再开。",
        "few": "只差一点时，加时间留到最后一段再开。",
        "cantFind": "找不到目标，先养大体型，再开方向指引。",
        "scattered": "小目标散开就用磁铁，别来回跑。",
        "default": "先确认还差多少，再选道具。"
      },
      "roast": {
        "earlyUse": "{item}用得有点早，下回晚点再开。",
        "few": "只差那么一口，下回把加时间留到最后一段，别太早交出去。",
        "cantFind": "找不到目标就一直转圈？下回先把体型养大，再开方向指引。",
        "scattered": "小零食撒一地，下回试试磁铁，腿会感谢你。",
        "default": "下回先看清还差多少，再决定开哪个道具，别乱按。"
      }
    },
    "tones": {
      "gentle": {
        "label": "温柔鼓励",
        "hint": "语气轻，多鼓励，建议用商量的口吻。",
        "advice": {
          "add_time": {
            "yes": "就差一点了，这时候开加时间更划算。",
            "maybe": "就差一点了。如果还有加时间，可以考虑这时候用，更划算。"
          },
          "guide": {
            "yes": "剩下的目标不多了，可以开方向指引找找看。",
            "maybe": "如果还有方向指引，可以考虑开一下，帮你少绕点路。"
          },
          "magnet": {
            "yes": "这片小目标散得有点开，用磁铁吸一下，可能比来回跑省时间。",
            "maybe": "如果还有磁铁，可以考虑用一下，小目标散开的时候能省些来回跑的力气。"
          },
          "hold_grow": {
            "yes": "现在黑洞还小，先吃周围的小零食攒着，变大道具留着。",
            "maybe": "现在黑洞还小，先吃周围的小零食攒着。如果还有变大道具，先留着。"
          },
          "grow": {
            "yes": "附近有吞不下的大目标，这时候开黑洞变大，也许能一口气清掉一片。",
            "maybe": "如果还有黑洞变大，可以考虑用在这里，附近那个大家伙也许就能吞下了。"
          },
          "tip_open": "先从身边的小目标吃起，不用急，稳稳攒着。",
          "tip_mid": "回头看看之前吞不下的目标，现在也许可以回收了，边角也留意一下有没有漏掉的。",
          "tip_stuck": "先吃能吞下的小目标，把黑洞养大一点，再考虑方向指引。",
          "tip_sprint": "到最后一段了，先看看还差多少，再决定要不要用道具。",
          "ask_remaining": "想给你更准的建议，告诉我现在大概还差多少目标，好吗？",
          "ask_growClears": "那个大目标，你觉得变大之后能清理一片吗？告诉我，我再帮你看。"
        },
        "result": {
          "clear": "{call}通关啦！这一局你跑得很棒，辛苦了。",
          "close": "差一点确实可惜。想听一句下次能试的办法，还是先歇会儿？",
          "fail": "这局辛苦了。",
          "quit": "好，先到这儿。没跑完也没关系。",
          "progress": "这次你在{stage}阶段用了{item}，还标记它帮上了忙。要把这个小进步记下来吗？",
          "tipIntro": "下次可以这样试试：",
          "rest": "好，今天就到这儿。下次想玩了再来找我。"
        },
        "system": {
          "start": "我在角落陪着你，需要时点我一下。",
          "quietOn": "好，我安静陪着你。需要时再叫我。",
          "quietOff": "我回来啦，有需要就说。",
          "toneSession": "好，这一局换成{tone}语气。",
          "toneDefault": "好，以后默认用{tone}语气。",
          "toneBack": "已换回默认语气（{tone}）。",
          "toneAsk": "我没法确定你想要哪种语气，点下面的按钮选一个吧。",
          "unknown": "这个我还听不懂。可以试试：温柔一点、教练模式、吐槽一下、换回默认。",
          "moodTired": "听起来这几把玩得有点累。想聊两句，还是我安静陪你？",
          "used": "记下啦：{item}，{stage}阶段。局后可以再补充效果。",
          "breakNudge": "连着跑了几局了，要不要歇一会儿？不歇也没关系。"
        },
        "reminder": {
          "daily": "{call}{title}的时间到了，有空看一眼就好～",
          "eventStart": "{call}{title}开始了，想去的时候再去就行～",
          "eventEnd": "{call}{title}快到截止时间了（{end}），不想错过的话看一眼～",
          "summary": "{call}{title}：今天还有 {n} 项没完成，有空看看就好～",
          "test": "这是一条测试提醒，不会计入今天的次数～",
          "greet": "{call}今天想怎么玩？我陪你。"
        }
      },
      "coach": {
        "label": "干脆教练",
        "hint": "短句，直接给结论，不绕弯。",
        "advice": {
          "add_time": {
            "yes": "差得很少，现在开加时间。",
            "maybe": "差得很少。有加时间的话，现在用。"
          },
          "guide": {
            "yes": "目标不多了，开方向指引，别再绕。",
            "maybe": "有方向指引就开，别再绕圈。"
          },
          "magnet": {
            "yes": "小目标太散，用磁铁，省掉来回跑。",
            "maybe": "有磁铁的话现在用，小目标太散了。"
          },
          "hold_grow": {
            "yes": "黑洞还小，变大道具先留着。先吃小的，攒体型。",
            "maybe": "黑洞还小。先吃小的，攒体型。有变大道具的话先留着。"
          },
          "grow": {
            "yes": "大目标就在附近，开黑洞变大，清一片。",
            "maybe": "有黑洞变大的话，用在这个大目标上。"
          },
          "tip_open": "先清身边的小目标，路线保持紧凑。",
          "tip_mid": "回收之前吞不下的目标，检查边角。",
          "tip_stuck": "先吃能吞的，把体型养起来，再考虑方向指引。",
          "tip_sprint": "进最后阶段了。先确认还差多少，再决定用什么。",
          "ask_remaining": "还差多少目标？告诉我，我才能判断。",
          "ask_growClears": "变大之后能清理一片吗？回答我，再给结论。"
        },
        "result": {
          "clear": "{call}通关。干净利落。",
          "close": "差一点确实可惜。想听一句下次能试的办法，还是先歇会儿？",
          "fail": "这局辛苦了。",
          "quit": "好，先到这儿。",
          "progress": "这次你在{stage}阶段用了{item}，还标记它帮上了忙。要把这个小进步记下来吗？",
          "tipIntro": "下一局这样调：",
          "rest": "好，今天就到这儿。下次想玩了再来找我。"
        },
        "system": {
          "start": "我在角落。需要建议就点我。",
          "quietOn": "收到，我先安静。要建议时点“给个建议”。",
          "quietOff": "恢复提示。",
          "toneSession": "好，这一局用{tone}语气。",
          "toneDefault": "记下了，以后默认{tone}语气。",
          "toneBack": "已换回默认语气（{tone}）。",
          "toneAsk": "语气没听明白。点下面的按钮选一个。",
          "unknown": "没听懂。可以说：温柔一点、教练模式、吐槽一下、换回默认。",
          "moodTired": "听起来这几把玩得有点累。想聊两句，还是我安静陪你？",
          "used": "已记录：{item}，{stage}阶段。局后补效果。",
          "breakNudge": "连着跑了几局了。歇一会儿，也可以不歇。"
        },
        "reminder": {
          "daily": "{call}{title}，到点了。",
          "eventStart": "{call}{title}已开始。想去就去。",
          "eventEnd": "{call}{title}快截止了（{end}）。需要的话现在看。",
          "summary": "{call}{title}：还有 {n} 项没完成。",
          "test": "测试提醒，不计入今天的次数。",
          "greet": "{call}今天定个目标，再开跑。"
        }
      },
      "roast": {
        "label": "吐槽陪玩",
        "hint": "拿局势开玩笑，不拿失利开玩笑；可在设置里关掉玩笑。",
        "advice": {
          "add_time": {
            "yes": "就差这么一口了，加时间别留着过年，现在开。",
            "maybe": "就差这么一口了。要是加时间还在，现在不开更待何时？"
          },
          "guide": {
            "yes": "这圈转得挺投入，不过方向指引能帮你省点腿，开一下？",
            "maybe": "路线都快跑出花来了。如果还有方向指引，可以考虑开一下。"
          },
          "magnet": {
            "yes": "小零食撒得到处都是，一个个追也行，磁铁一吸更省腿。",
            "maybe": "这些小零食在跟你玩捉迷藏。如果还有磁铁，可以考虑吸一下。"
          },
          "hold_grow": {
            "yes": "刚开局就想开变大？黑洞还是颗小豆子，先吃点零食再说，变大道具留着。",
            "maybe": "刚开局就想开变大？黑洞还是颗小豆子，先吃点零食再说。变大道具要是还有，先留着。"
          },
          "grow": {
            "yes": "那个大家伙你盯半天了，开黑洞变大，一口吞掉。",
            "maybe": "那个大家伙看着就馋人。如果还有黑洞变大，可以考虑这时候用。"
          },
          "tip_open": "先把身边的小零食扫一圈，别急着摆大场面。",
          "tip_mid": "之前吞不下的那些，现在可以回头收拾了。边角也瞄一眼，别留遗产。",
          "tip_stuck": "卡住了？先吃点能吞的把自己养胖点，再考虑方向指引。",
          "tip_sprint": "最后一段了，先看看还差多少，别瞎开道具。",
          "ask_remaining": "还差多少目标？你不说我可不会猜，我又看不到你的屏幕。",
          "ask_growClears": "那个大目标，变大后能清理一片吗？我看不到屏幕，你说了算。"
        },
        "result": {
          "clear": "{call}通关了？可以嘛，这局算你赢。",
          "close": "差一点确实可惜。想听一句下次能试的办法，还是先歇会儿？",
          "fail": "这局辛苦了。",
          "quit": "好，先到这儿。下回再战。",
          "progress": "这次你在{stage}阶段用了{item}，还标记它帮上了忙。要把这个小进步记下来吗？",
          "tipIntro": "给你一句实在话：",
          "rest": "好，今天就到这儿。下次想玩了再来找我。"
        },
        "system": {
          "start": "我在角落看着呢，需要吐槽……啊不，需要建议就点我。",
          "quietOn": "行，我闭嘴。想听我说话再叫我。",
          "quietOff": "我回来了，憋坏了。",
          "toneSession": "行，这一局开启{tone}模式。",
          "toneDefault": "行，以后默认{tone}模式。",
          "toneBack": "已换回默认语气（{tone}）。",
          "toneAsk": "你到底想要哪种？点下面的按钮选一个。",
          "unknown": "没听懂。可以说：温柔一点、教练模式、吐槽一下、换回默认。",
          "moodTired": "听起来这几把玩得有点累。想聊两句，还是我安静陪你？",
          "used": "记下了：{item}，{stage}阶段。局后补效果。",
          "breakNudge": "连着跑了好几局了，歇一会儿？当然，不歇也行。"
        },
        "reminder": {
          "daily": "{call}{title}到点了，奖励可不会自己跑过来。",
          "eventStart": "{call}{title}开始了，想去的时候再去，不急。",
          "eventEnd": "{call}{title}快截止了（{end}），要的话抓紧瞄一眼。",
          "summary": "{call}{title}：今天还剩 {n} 项，有空溜达过去看看。",
          "test": "测试提醒，不计入今天的次数，放心点。",
          "greet": "{call}今天打算怎么折腾？我看着。"
        }
      }
    }
  }
};
