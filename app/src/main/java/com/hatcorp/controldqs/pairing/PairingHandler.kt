package com.hatcorp.controldqs.pairing

import com.hatcorp.controldqs.pairing.PairingHttp.Request
import com.hatcorp.controldqs.pairing.PairingHttp.Response
import com.hatcorp.controldqs.setup.ResolverInput
import java.security.MessageDigest

/** The words on the phone page, so they can come from the app's string resources. */
data class PageText(
    val title: String,
    val intro: String,
    val resolverLabel: String,
    val resolverHint: String,
    val clientLabel: String,
    val clientHint: String,
    val send: String,
    val errorEmpty: String,
    val errorInvalid: String,
    val doneTitle: String,
    val doneBody: String,
    val expiredTitle: String,
    val expiredBody: String,
)

/**
 * Decides what the phone gets for each request. One successful form submission ends the session;
 * so do [MAX_BAD_TOKENS] wrong codes.
 *
 * - `GET /?t=CODE` shows the form.
 * - `POST /` with the code and the fields sends them to the TV ([onReceived]) if they're valid.
 * - Requests whose Host header isn't this TV's address are refused, so a web page elsewhere can't
 *   reach the form through a DNS-rebinding trick.
 */
internal class PairingHandler(
    private val token: String,
    private val expectedHost: String,
    private val text: PageText,
    private val onReceived: (ResolverInput.Result.Valid) -> Unit,
) {
    @Volatile var isFinished = false
        private set

    private var badTokens = 0

    @Synchronized
    fun handle(request: Request): Response {
        if (!request.headers["host"].equals(expectedHost, ignoreCase = true)) {
            return Response(400, "Bad Request", page(text.expiredTitle, "<p>${e(text.expiredBody)}</p>"))
        }
        if (isFinished) return expired(410, "Gone")

        return when {
            request.path != "/" -> Response(404, "Not Found", page(text.expiredTitle, "<p>${e(text.expiredBody)}</p>"))
            request.method == "GET" -> {
                if (!checkToken(request.query["t"])) expired(403, "Forbidden") else form()
            }
            request.method == "POST" -> {
                val form = PairingHttp.decodeForm(request.body)
                if (!checkToken(form["t"])) return expired(403, "Forbidden")
                val resolver = form["resolver"].orEmpty()
                val client = form["client"].orEmpty()
                when (val result = ResolverInput.validate(resolver, client)) {
                    is ResolverInput.Result.Valid -> {
                        isFinished = true
                        onReceived(result)
                        Response(200, "OK", page(text.doneTitle, "<p>${e(text.doneBody)}</p>"))
                    }
                    ResolverInput.Result.Empty -> form(resolver, client, text.errorEmpty)
                    ResolverInput.Result.InvalidResolverId -> form(resolver, client, text.errorInvalid)
                }
            }
            else -> Response(405, "Method Not Allowed", page(text.expiredTitle, "<p>${e(text.expiredBody)}</p>"))
        }
    }

    private fun checkToken(candidate: String?): Boolean {
        val ok = candidate != null &&
            MessageDigest.isEqual(candidate.toByteArray(Charsets.UTF_8), token.toByteArray(Charsets.UTF_8))
        if (!ok && ++badTokens >= MAX_BAD_TOKENS) isFinished = true
        return ok
    }

    private fun expired(status: Int, reason: String) =
        Response(status, reason, page(text.expiredTitle, "<p>${e(text.expiredBody)}</p>"))

    private fun form(resolver: String = "", client: String = "", error: String? = null): Response {
        val errorHtml = error?.let { """<p class="error" role="alert">${e(it)}</p>""" }.orEmpty()
        val body = """
            <p>${e(text.intro)}</p>
            <form method="post" action="/" autocomplete="off">
              <input type="hidden" name="t" value="${e(token)}">
              <label for="resolver">${e(text.resolverLabel)}</label>
              <input id="resolver" name="resolver" value="${e(resolver)}" required autofocus
                     autocapitalize="none" autocorrect="off" spellcheck="false" maxlength="512">
              <small>${e(text.resolverHint)}</small>
              <label for="client">${e(text.clientLabel)}</label>
              <input id="client" name="client" value="${e(client)}" maxlength="${ResolverInput.MAX_CLIENT_NAME}"
                     autocapitalize="none" autocorrect="off" spellcheck="false">
              <small>${e(text.clientHint)}</small>
              $errorHtml
              <button type="submit">${e(text.send)}</button>
            </form>
        """.trimIndent()
        return Response(200, "OK", page(text.title, body))
    }

    private fun page(title: String, body: String) = """
        <!doctype html>
        <html lang="en">
        <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <meta name="referrer" content="no-referrer">
        <title>${e(title)}</title>
        <style>
          :root { color-scheme: dark; }
          body { margin: 0; min-height: 100vh; background: #0b1030; color: #eef0ff;
                 font: 16px/1.5 system-ui, -apple-system, "Segoe UI", Roboto, sans-serif; }
          main { max-width: 440px; margin: 0 auto; padding: 32px 20px; }
          h1 { font-size: 24px; margin: 0 0 12px; }
          p { color: #b9bfe6; }
          label { display: block; margin: 20px 0 6px; font-weight: 600; }
          input { box-sizing: border-box; width: 100%; padding: 14px; font-size: 17px; border-radius: 12px;
                  border: 2px solid #3a4280; background: #151b47; color: #fff; }
          input:focus { outline: none; border-color: #a78bfa; }
          small { display: block; margin-top: 6px; color: #8e95c7; }
          button { width: 100%; margin-top: 28px; padding: 16px; font-size: 18px; font-weight: 600;
                   border: 0; border-radius: 999px; background: #7c5cf6; color: #fff; }
          .error { color: #ff8a8a; margin-top: 16px; }
        </style>
        </head>
        <body><main>
        <h1>${e(title)}</h1>
        $body
        </main></body>
        </html>
    """.trimIndent()

    private fun e(s: String) = PairingHttp.escape(s)

    companion object {
        const val MAX_BAD_TOKENS = 10
    }
}
