package com.souqelgomaa.app

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient

// لازم نحتفظ بالصفحة لحد ما الطباعة تبدأ
private var printing: WebView? = null

fun printHtml(c: Context, job: String, html: String) {
    runCatching {
        val web = WebView(c)
        printing = web
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                runCatching {
                    val manager = c.getSystemService(Context.PRINT_SERVICE) as PrintManager
                    manager.print(job, view.createPrintDocumentAdapter(job),
                        PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
                }.onFailure { c.toast("تعذرت الطباعة") }
            }
        }
        web.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }.onFailure { c.toast("تعذرت الطباعة") }
}