package com.example.task_3.di

import com.example.task_3.data.api.LocalApiServerFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ApiModule {
    @Provides
    @Singleton
    fun provideLocalApiServerFactory(photos: com.example.task_3.data.CoachPhotos): LocalApiServerFactory =
        LocalApiServerFactory(photos = photos)
}
