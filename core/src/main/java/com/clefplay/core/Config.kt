package com.clefplay.core

/**
 * Paste your Supabase project values here (Supabase dashboard > Project Settings > API).
 * The anon key is meant to be public: the database rules (backend/schema.sql) are what protect your data.
 * NEVER put the "service_role" key in the app.
 */
object Config {
    const val SUPABASE_URL = "https://YOUR-PROJECT-ID.supabase.co"
    const val ANON_KEY = "YOUR-ANON-PUBLIC-KEY"
    const val GITHUB = "https://github.com/Rahul-Dahale/Clefplay"
    val configured: Boolean get() = !SUPABASE_URL.contains("YOUR-PROJECT") && !ANON_KEY.startsWith("YOUR-")
}
