package com.liuzh.z8transfer.pixelshift

import androidx.annotation.Keep
@Keep internal fun interface ShiftProgress { fun keepGoing(percent:Int):Boolean }
@Keep internal object ShiftNative {
    init { System.loadLibrary("z8pixel") }
    external fun unpack(input:String, output:String):DoubleArray
    external fun raster(paths:Array<String>, meta:DoubleArray, dx:IntArray, dy:IntArray, black:IntArray,
                        crop:IntArray, out:Int, header:ByteArray, cb:ShiftProgress)
}

