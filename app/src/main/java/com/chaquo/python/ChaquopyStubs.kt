package com.chaquo.python

class PyObject {
    fun callAttr(name: String, vararg args: Any?): PyObject = this
    @Suppress("UNCHECKED_CAST")
    fun <T> toJava(clazz: Class<T>): T? = null
    fun asList(): List<PyObject> = emptyList()
    fun asMap(): Map<PyObject, PyObject> = emptyMap()
    fun toInt(): Int = 0
    fun toLong(): Long = 0L
    fun toFloat(): Float = 0f
    fun toDouble(): Double = 0.0
    fun toBoolean(): Boolean = false
    override fun toString(): String = ""
}

class Python {
    fun getModule(name: String): PyObject = PyObject()

    companion object {
        fun isStarted(): Boolean = false
        fun start(platform: Any?) {}
        fun getInstance(): Python = Python()
    }
}
