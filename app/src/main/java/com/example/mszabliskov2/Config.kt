package com.example.mszabliskov2

/** Wszystkie adresy i klucze w jednym miejscu. Puste pole = funkcja jest wyłączona. */
object Config {
    /** Adres "raw" pliku churches.json z GitHuba. Bez niego działają tylko dane wbudowane. */
    const val DATA_URL = ""

    /** Projekt Supabase do głosowania. Klucz "publishable" albo "anon", nigdy "secret". */
    const val SUPABASE_URL = ""
    const val SUPABASE_KEY = ""

    /** Adres e-mail do zgłaszania błędów. */
    const val REPORT_EMAIL = ""
}
