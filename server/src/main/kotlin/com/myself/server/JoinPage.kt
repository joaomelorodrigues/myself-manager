package com.myself.server

import com.myself.app.sharelink.joinAppLink
import kotlinx.serialization.json.JsonPrimitive

/**
 * The page an invite's link opens (`/join/<code>`): links sent by message apps can't open
 * `myself://` themselves, so this page does, and shows the code for pasting in the app. It says
 * nothing about the space: the invite tells that once it is opened in the app. With [certificate],
 * it links to the server's CA, which a new phone installs before signing in.
 */
fun joinPage(publicUrl: String, code: String, certificate: Boolean = false): String {
    val link = joinAppLink(publicUrl, code)
    val app = html(link)
    // In the script as a JSON string: HTML entities mean nothing there.
    val script = JsonPrimitive(link).toString().replace("<", "\\u003c")
    val shown = html(code)
    val install = if (certificate) {
        "\n  <p>New to Myself on this phone? Before you sign in, install the server's certificate: <a href=\"/ca.crt\">myself-ca.crt</a>.</p>"
    } else {
        ""
    }
    return """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="robots" content="noindex">
<title>An invite to Myself</title>
<style>
  body { font-family: system-ui, sans-serif; background: #f6f4ef; color: #1d1b16; margin: 0; padding: 48px 24px; }
  main { max-width: 420px; margin: 0 auto; text-align: center; }
  h1 { font-size: 24px; margin: 0 0 12px; }
  p { color: #5c574c; line-height: 1.5; }
  a.button { display: inline-block; margin: 24px 0; padding: 14px 28px; border-radius: 999px; background: #2f6b4f; color: #fff; text-decoration: none; font-weight: 600; }
  code { display: block; word-break: break-all; background: #fff; border-radius: 12px; padding: 12px; font-size: 14px; }
</style>
</head>
<body>
<main>
  <h1>You're invited to Myself</h1>
  <p>Open the invite in the Myself app to see what it is and join.</p>
  <a class="button" href="$app">Open in Myself</a>
  <p>If nothing opens, copy this whole page's address, or the code below, into the app.</p>
  <code>$shown</code>$install
</main>
<script>location.href = $script;</script>
</body>
</html>
"""
}

private fun html(text: String): String = buildString {
    text.forEach { c ->
        when (c) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&#39;")
            else -> append(c)
        }
    }
}
