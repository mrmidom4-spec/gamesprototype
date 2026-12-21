# مواصفات حزمة اللعبة (مسودة 0.1)

## manifest.json (في جذر الـ zip)
{
  "id": "domino",                       // حروف إنجليزية وأرقام و - _ فقط
  "name": { "ar": "دومينو", "en": "Domino" },
  "version": "1.0.0",
  "engine": "godot" | "html5",
  "entry": "index.html",
  "orientation": "landscape" | "portrait" | "any",
  "players": { "min": 2, "max": 4 },
  "modes": ["pass_and_play", "vs_computer", "hotspot"]
}

## الواجهة window.Platform
من اللعبة إلى الحاوية:
- Platform.ready()      // اللعبة جاهزة، ستصلها onInit
- Platform.send(data)   // إرسال حركة (يُفعَّل مع الـ Hotspot)
- Platform.exit()       // العودة للرئيسية

من الحاوية إلى اللعبة (عيّن الدوال قبل ready):
- Platform.onInit({ mode, myIndex, players:[{index,name,isBot}] })
- Platform.onMessage(fromIndex, data)   // لاحقًا
- Platform.onPlayerLeft(index)          // لاحقًا: حوّله إلى بوت
- Platform.onPlayerReturned(index)      // لاحقًا

## ملاحظات Godot
- صدّر للويب مع إيقاف Thread Support (Godot 4.3+) حتى لا يحتاج SharedArrayBuffer.
- استدعِ الواجهة عبر JavaScriptBridge.get_interface("Platform").
