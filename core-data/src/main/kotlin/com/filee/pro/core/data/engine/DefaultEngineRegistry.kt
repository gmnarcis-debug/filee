package com.filee.pro.core.data.engine

import com.filee.pro.core.engineapi.ConversionEngine
import com.filee.pro.core.engineapi.ConversionOptions
import com.filee.pro.core.engineapi.EngineDescriptor
import com.filee.pro.core.engineapi.EngineRegistry
import com.filee.pro.core.formats.FormatDescriptor

class DefaultEngineRegistry(
    engines: List<ConversionEngine>
) : EngineRegistry {

    private val engineList: List<ConversionEngine> = engines.toList()
    private val byId: Map<String, ConversionEngine> = engineList.associateBy { it.descriptor.id }

    override fun allDescriptors(): List<EngineDescriptor> = engineList.map { it.descriptor }

    override fun engineById(engineId: String): ConversionEngine? = byId[engineId]

    override fun findEngine(
        input: FormatDescriptor,
        target: FormatDescriptor,
        options: ConversionOptions
    ): ConversionEngine? = engineList.firstOrNull { it.supports(input, target, options) }
}
