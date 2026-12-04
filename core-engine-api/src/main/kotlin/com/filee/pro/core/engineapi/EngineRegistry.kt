package com.filee.pro.core.engineapi

import com.filee.pro.core.formats.FormatDescriptor

interface EngineRegistry {
    fun allDescriptors(): List<EngineDescriptor>
    fun engineById(engineId: String): ConversionEngine?
    fun findEngine(
        input: FormatDescriptor,
        target: FormatDescriptor,
        options: ConversionOptions = ConversionOptions()
    ): ConversionEngine?
}
