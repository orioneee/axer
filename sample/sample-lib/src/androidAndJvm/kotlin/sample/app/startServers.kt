package sample.app

import io.github.orioneee.Axer
import io.github.orioneee.runMcpServerIfNotRunning
import io.github.orioneee.runServerIfNotRunning

fun startServersByHand() {
    SampleSetup.startServers = { scope ->
        Axer.runServerIfNotRunning(scope)
        Axer.runMcpServerIfNotRunning(scope)
    }
}
