package com.example.data

import android.content.Context

object WebCompanionBuilder {
    fun buildStandaloneHtml(context: Context, prefillLanUrl: String = ""): String {
        val baseHtml = context.assets.open("so_thu_chi_web_base.html")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        if (prefillLanUrl.isBlank()) return baseHtml

        val safeUrl = prefillLanUrl.replace("\"", "").trim()
        val prefillScript = """
<script>
(function(){
  try {
    var k='stc-pro-lan-cfg';
    var cur=JSON.parse(localStorage.getItem(k)||'{}');
    if(!cur.url){ cur.url="$safeUrl"; cur.auto=true; localStorage.setItem(k, JSON.stringify(cur)); }
  } catch(e){}
})();
</script>
""".trimIndent()
        val idx = baseHtml.lastIndexOf("</body>", ignoreCase = true)
        return if (idx >= 0) {
            baseHtml.substring(0, idx) + prefillScript + baseHtml.substring(idx)
        } else {
            baseHtml + prefillScript
        }
    }

    fun buildLanServerScript(): String = """
        #!/usr/bin/env python3
        \"\"\"
        May chu dong bo JSON mang noi bo (LAN Sync Server) cho So Thu Chi Pro v4
        Cach chay: python3 lan-sync-server.py [cong, mac dinh 8765] [ma_pin_tuy_chon]
        \"\"\"
        import http.server, json, os, socket, sys

        PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 8765
        PIN = sys.argv[2] if len(sys.argv) > 2 else ""
        DATA_FILE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "so-thu-chi-lan.json")

        def get_lan_ips():
            ips = []
            try:
                s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
                s.connect(("8.8.8.8", 80))
                ips.append(s.getsockname()[0])
                s.close()
            except Exception:
                pass
            return ips or ["127.0.0.1"]

        class SyncHandler(http.server.BaseHTTPRequestHandler):
            def _cors(self):
                self.send_header("Access-Control-Allow-Origin", "*")
                self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
                self.send_header("Access-Control-Allow-Headers", "Content-Type, X-Sync-Pin")
            def _check_pin(self):
                if PIN and self.headers.get("X-Sync-Pin", "") != PIN:
                    self.send_response(403); self._cors(); self.end_headers()
                    self.wfile.write(b'{"error":"Sai ma PIN"}')
                    return False
                return True
            def do_OPTIONS(self):
                self.send_response(204); self._cors(); self.end_headers()
            def do_GET(self):
                if not self._check_pin(): return
                data = b'{}'
                if os.path.exists(DATA_FILE):
                    with open(DATA_FILE, "rb") as f: data = f.read() or b'{}'
                self.send_response(200); self._cors()
                self.send_header("Content-Type", "application/json; charset=utf-8")
                self.end_headers(); self.wfile.write(data)
            def do_POST(self):
                if not self._check_pin(): return
                length = int(self.headers.get("Content-Length", 0))
                raw = self.rfile.read(length)
                json.loads(raw.decode("utf-8"))
                tmp_file = DATA_FILE + ".tmp"
                with open(tmp_file, "wb") as f: f.write(raw)
                os.replace(tmp_file, DATA_FILE)
                self.send_response(200); self._cors()
                self.send_header("Content-Type", "application/json")
                self.end_headers(); self.wfile.write(b'{"ok":true}')

        if __name__ == "__main__":
            for ip in get_lan_ips():
                print(f"Nhap dia chi nay vao app Android: http://{ip}:{PORT}/sync")
            http.server.ThreadingHTTPServer(("0.0.0.0", PORT), SyncHandler).serve_forever()
    """.trimIndent()
}
