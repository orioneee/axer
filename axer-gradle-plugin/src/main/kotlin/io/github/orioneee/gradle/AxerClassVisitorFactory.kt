package io.github.orioneee.gradle

import com.android.build.api.instrumentation.AsmClassVisitorFactory
import com.android.build.api.instrumentation.ClassContext
import com.android.build.api.instrumentation.ClassData
import com.android.build.api.instrumentation.InstrumentationParameters
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.Input
import org.objectweb.asm.ClassVisitor

abstract class AxerClassVisitorFactory : AsmClassVisitorFactory<AxerClassVisitorFactory.Parameters> {
    interface Parameters : InstrumentationParameters {
        @get:Input
        val features: SetProperty<Feature>

        @get:Input
        val servers: Property<ServersConfig>
    }

    override fun isInstrumentable(classData: ClassData) = isInstrumentable(classData.className)

    override fun createClassVisitor(classContext: ClassContext, nextClassVisitor: ClassVisitor): ClassVisitor {
        val options = parameters.get()
        return ClientVisitor(
            nextClassVisitor, classContext.currentClassData.className, options.features.get(), options.servers.get(),
        )
    }
}
