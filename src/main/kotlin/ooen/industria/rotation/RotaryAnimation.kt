package ooen.industria.rotation

private const val DEGREES_PER_TORQUE = 3f
private const val FULL_TURN = 360f
private const val TORQUE_SAMPLE_TICKS = 10L

internal class RotaryAnimation {
    private var rotation = 0f
    private var speed = 0f
    private var sampleIn = 0L

    fun angle(partialTick: Float): Float = rotation + speed * partialTick

    fun tick(readTorque: () -> Int) {
        if (sampleIn-- <= 0L) {
            speed = readTorque() * DEGREES_PER_TORQUE
            sampleIn = TORQUE_SAMPLE_TICKS
        }
        rotation = (rotation + speed) % FULL_TURN
    }
}
