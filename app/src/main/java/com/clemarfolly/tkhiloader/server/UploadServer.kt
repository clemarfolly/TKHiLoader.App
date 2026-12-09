package com.clemarfolly.tkhiloader.server

import com.clemarfolly.tkhiloader.data.LocalLibrary
import fi.iki.elonen.NanoHTTPD
import java.io.File
import java.io.FileInputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URLEncoder

/**
 * Servidor HTTP embarcado: permite que um navegador no computador
 * envie, baixe e apague programas da biblioteca local do app.
 */
class UploadServer(port: Int, private val library: LocalLibrary) : NanoHTTPD(port) {

    override fun serve(session: IHTTPSession): Response = try {
        val uri = session.uri ?: "/"
        when {
            session.method == Method.GET && (uri == "/" || uri == "/index.html") -> page()
            session.method == Method.POST && uri == "/upload" -> upload(session)
            session.method == Method.POST && uri == "/delete" -> delete(session)
            session.method == Method.GET && uri.startsWith("/files/") -> download(uri.removePrefix("/files/"))
            else -> newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Não encontrado")
        }
    } catch (e: Exception) {
        newFixedLengthResponse(Response.Status.INTERNAL_ERROR, MIME_PLAINTEXT, "Erro: ${e.message}")
    }

    private fun upload(session: IHTTPSession): Response {
        val len = session.headers["content-length"]?.toLongOrNull() ?: 0
        if (len > MAX_UPLOAD) {
            return newFixedLengthResponse(Response.Status.BAD_REQUEST, MIME_PLAINTEXT, "Arquivo grande demais")
        }
        val files = HashMap<String, String>()
        session.parseBody(files)
        val names = session.parameters["file"].orEmpty()
        val saved = ArrayList<String>()
        val rejected = ArrayList<String>()
        // NanoHTTPD guarda vários arquivos do mesmo campo como "file", "file2", "file3"...
        for ((key, tmp) in files) {
            if (key != "file" && !(key.startsWith("file") && key.removePrefix("file").toIntOrNull() != null)) continue
            val idx = if (key == "file") 0 else key.removePrefix("file").toInt() - 1
            val original = names.getOrNull(idx) ?: continue
            if (!LocalLibrary.isProgram(original)) {
                rejected += original
                continue
            }
            saved += library.saveFrom(original, File(tmp))
        }
        val ajax = session.headers["x-requested-with"] != null
        if (ajax) {
            val msg = buildString {
                if (saved.isNotEmpty()) append("Enviado: ${saved.joinToString()}")
                if (rejected.isNotEmpty()) {
                    if (isNotEmpty()) append(" | ")
                    append("Formato não suportado: ${rejected.joinToString()}")
                }
            }
            val status = if (saved.isEmpty()) Response.Status.BAD_REQUEST else Response.Status.OK
            return newFixedLengthResponse(status, "text/plain; charset=utf-8", msg)
        }
        return redirectHome()
    }

    private fun delete(session: IHTTPSession): Response {
        session.parseBody(HashMap())
        val name = session.parameters["name"]?.firstOrNull()
        if (name != null) library.delete(name)
        return redirectHome()
    }

    private fun download(encoded: String): Response {
        val name = java.net.URLDecoder.decode(encoded, "UTF-8")
        val f = library.file(name)
            ?: return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Não encontrado")
        val r = newFixedLengthResponse(Response.Status.OK, "application/octet-stream", FileInputStream(f), f.length())
        r.addHeader("Content-Disposition", "attachment; filename=\"${f.name.replace("\"", "")}\"")
        return r
    }

    private fun redirectHome(): Response =
        newFixedLengthResponse(Response.Status.REDIRECT_SEE_OTHER, MIME_HTML, "").apply { addHeader("Location", "/") }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun page(): Response {
        library.refresh()
        val rows = library.files.value.joinToString("\n") { f ->
            val url = "/files/" + URLEncoder.encode(f.name, "UTF-8").replace("+", "%20")
            """<tr><td><a href="$url">${esc(f.name)}</a></td><td class="n">${f.size} B</td>
               <td><form method="post" action="/delete" onsubmit="return confirm('Apagar ${esc(f.name).replace("'", "\\'")}?')">
               <input type="hidden" name="name" value="${esc(f.name)}"><button class="del">Apagar</button></form></td></tr>"""
        }.ifEmpty { """<tr><td colspan="3" class="empty">Nenhum programa na biblioteca.</td></tr>""" }

        val html = """<!DOCTYPE html>
<html lang="pt-BR"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>TK HiLoader – Biblioteca</title>
<style>
body{font-family:system-ui,sans-serif;background:#1b1b1f;color:#e6e1e5;margin:0;padding:24px;max-width:860px;margin:auto}
h1{color:#ff9800;margin-top:0}
#drop{border:2px dashed #ff9800;border-radius:12px;padding:32px;text-align:center;margin-bottom:24px;cursor:pointer}
#drop.over{background:#33291a}
table{width:100%;border-collapse:collapse}
td{padding:8px;border-bottom:1px solid #333}
td.n{text-align:right;color:#aaa;white-space:nowrap}
a{color:#ffb74d}
button{background:#ff9800;color:#000;border:0;border-radius:8px;padding:8px 14px;font-weight:600;cursor:pointer}
button.del{background:#5c2b29;color:#ffb4ab}
.empty{color:#888;text-align:center}
#status{margin:12px 0;min-height:1.2em;color:#ffcc80}
</style></head><body>
<h1>TK HiLoader</h1>
<p>Envie programas ZX81 / TK85 (<b>.p</b>, <b>.81</b>, <b>.p81</b>) para a biblioteca do telefone.</p>
<div id="drop">Arraste os arquivos aqui ou clique para escolher
<form id="f" method="post" action="/upload" enctype="multipart/form-data">
<input id="file" type="file" name="file" multiple accept=".p,.81,.p81,.P" style="display:none">
<noscript><input type="file" name="file" multiple><button>Enviar</button></noscript></form></div>
<div id="status"></div>
<table>$rows</table>
<script>
const drop=document.getElementById('drop'),input=document.getElementById('file'),st=document.getElementById('status');
drop.onclick=()=>input.click();
drop.ondragover=e=>{e.preventDefault();drop.classList.add('over')};
drop.ondragleave=()=>drop.classList.remove('over');
drop.ondrop=e=>{e.preventDefault();drop.classList.remove('over');send(e.dataTransfer.files)};
input.onchange=()=>send(input.files);
async function send(files){
  let msgs=[];
  for(const f of files){
    st.textContent='Enviando '+f.name+'...';
    const fd=new FormData();fd.append('file',f,f.name);
    try{const r=await fetch('/upload',{method:'POST',body:fd,headers:{'X-Requested-With':'fetch'}});msgs.push(await r.text());}
    catch(e){msgs.push('Falha: '+f.name);}
  }
  st.textContent=msgs.join(' | ');
  setTimeout(()=>location.reload(),900);
}
</script></body></html>"""
        return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", html)
    }

    companion object {
        const val MAX_UPLOAD = 8L * 1024 * 1024

        fun localIpv4Addresses(): List<String> = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .filter { !it.isLoopbackAddress }
                .mapNotNull { it.hostAddress }
                .distinct()
        }.getOrDefault(emptyList())
    }
}
