package sample.app

expect fun getAxerServerIp(): String?

expect fun runServerIfCan(): Boolean
expect fun stopServerIfCan()
expect fun runMcpIfCan()
expect fun stopMcpIfCan()
