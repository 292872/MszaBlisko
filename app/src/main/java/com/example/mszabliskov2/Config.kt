package com.example.mszabliskov2

/** Wszystkie adresy i klucze w jednym miejscu. Puste pole = funkcja jest wyłączona. */
object Config {
    /** Plik z godzinami mszy z całej Polski; GitHub odświeża go co piątek. Bez adresu działają dane wbudowane. */
    const val DATA_URL = "https://raw.githubusercontent.com/292872/MszaBlisko/dane/churches.json"

    /** Projekt Supabase do głosowania. Klucz "publishable" albo "anon", nigdy "secret". */
    const val SUPABASE_URL = ""
    const val SUPABASE_KEY = ""

    /** Adres e-mail do zgłaszania błędów. */
    const val REPORT_EMAIL = ""
}
