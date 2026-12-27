package com.developersancho.pantrixrortyanddemo.di

import com.developersancho.pantrixrortyanddemo.network.RickMortyApi
import com.pantrix.okhttp.api.PantrixEventListenerFactory
import com.pantrix.okhttp.api.PantrixOkHttpApplicationInterceptor
import com.squareup.moshi.Moshi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun moshi(): Moshi = Moshi.Builder().build()

    /**
     * The one place Pantrix touches the app's networking. Both halves are needed and they do
     * different jobs: the interceptor sees the request/response pair (method, url, status, bodies),
     * the event listener supplies the timings the interceptor cannot observe.
     *
     * They may be made before `Pantrix.init`, and without it the client is a plain one.
     */
    @Provides
    @Singleton
    fun okHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(PantrixOkHttpApplicationInterceptor())
        .eventListenerFactory(PantrixEventListenerFactory())
        .build()

    @Provides
    @Singleton
    fun retrofit(client: OkHttpClient, moshi: Moshi): Retrofit = Retrofit.Builder()
        .baseUrl("https://rickandmortyapi.com/api/")
        .client(client)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()

    @Provides
    @Singleton
    fun rickMortyApi(retrofit: Retrofit): RickMortyApi = retrofit.create(RickMortyApi::class.java)
}
