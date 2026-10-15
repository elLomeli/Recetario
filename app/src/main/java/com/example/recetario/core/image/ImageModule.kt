package com.example.recetario.core.image

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class ImageModule {

    @Binds
    abstract fun bindImageImporter(impl: DeviceImageImporter): ImageImporter

    @Binds
    abstract fun bindImageEnhancer(impl: DeviceImageEnhancer): ImageEnhancer
}
