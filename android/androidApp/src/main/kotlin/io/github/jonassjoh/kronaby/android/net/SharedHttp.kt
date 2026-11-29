package io.github.jonassjoh.kronaby.android.net

import okhttp3.OkHttpClient

/**
 * One OkHttp client behind every HTTP feature. Building a client from scratch loads the platform trust store and
 * gives it a connection pool and dispatcher threads of its own, so features derive theirs with
 * [OkHttpClient.newBuilder], which shares all of that. Created on first use, never while the app starts.
 */
internal object SharedHttp {
    val client: OkHttpClient by lazy { OkHttpClient() }
}
