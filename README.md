# Poranny brief – Android

Aplikacja z widżetem pokazująca codzienny brief (pogoda, krypto, portfel, siłownia, odcinek dnia, egzamin, trendy).

- Dane dnia: Supabase, tabela `brief_daily` (zapisuje poranne zadanie Claude'a).
- Siłownia: tabela `brief_gym_log` (treningi, ciężary, waga), widoczna tylko dla właściciela.
- Każdy push na `main` buduje APK (GitHub Actions) i publikuje go w zakładce Releases.
