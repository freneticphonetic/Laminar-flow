package com.example.engine

/** Coordinates are normalized to the event surface; displacement and pan are in dp. */
data class TouchPayload(
  val x: Float, val y: Float,
  val startX: Float=x, val startY: Float=y,
  val pointerCount:Int=1, val elapsedMs:Long=0,
  val maxDistanceDp:Float=0f, val deltaX:Float=0f,val deltaY:Float=0f,
  val scale:Float=1f,val rotation:Float=0f,
  val pointerIds:String="", val activeCount:Int=pointerCount, val activePointerIds:String=pointerIds
) {
  fun variables(id:String,trigger:EventTrigger):Map<String,String> = mapOf(
    "touchX" to x.coerceIn(0f,1f).toString(),"touchY" to y.coerceIn(0f,1f).toString(),
    "touchStartX" to startX.toString(),"touchStartY" to startY.toString(),
    "touchObject" to id,"touchEvent" to trigger.name,
    "touchCount" to pointerCount.toString(),"touchActiveCount" to activeCount.toString(),"touchActivePointerIds" to activePointerIds,"touchElapsedMs" to elapsedMs.toString(),
    "touchDistanceDp" to maxDistanceDp.toString(),"touchDeltaX" to deltaX.toString(),
    "touchDeltaY" to deltaY.toString(),"touchScale" to scale.toString(),
    "touchRotation" to rotation.toString(),"touchPointerIds" to pointerIds,
    "touchCancelled" to (trigger==EventTrigger.ON_TOUCH_CANCEL).toString()
  )
}

/** Registry for touch event operands. The editor uses this same vocabulary. */
object TouchCapabilities {
  data class Input(val name:String,val type:String,val unit:String="",val meaning:String)
  val inputs=listOf(
    Input("touchX","number","normalized","Horizontal position"),
    Input("touchY","number","normalized","Vertical position"),
    Input("touchStartX","number","normalized","Starting X"),
    Input("touchStartY","number","normalized","Starting Y"),
    Input("touchCount","number","fingers","Peak simultaneous pointers"),
    Input("touchActiveCount","number","fingers","Currently pressed pointers"),
    Input("touchElapsedMs","number","ms","Elapsed since first down"),
    Input("touchDistanceDp","number","dp","Maximum displacement"),
    Input("touchDeltaX","number","dp","Horizontal movement"),
    Input("touchDeltaY","number","dp","Vertical movement"),
    Input("touchScale","number","ratio","Incremental pinch scale"),
    Input("touchRotation","number","degrees","Incremental rotation"),
    Input("touchPointerIds","text",meaning="All pointer IDs in this gesture"),
    Input("touchActivePointerIds","text",meaning="Currently pressed pointer IDs"),
    Input("touchObject","text",meaning="Source object ID"),
    Input("touchEvent","text",meaning="Event identity"),
    Input("touchCancelled","boolean",meaning="Cancellation flag")
  )
  val values get()=inputs.map{it.name}
}

/** Tracks maximum displacement, never net displacement; returning to origin is not a tap. */
class GestureTracker(private val startMillis:Long) {
  private val starts=linkedMapOf<Long,Pair<Float,Float>>()
  var maxDistancePx=0f; private set
  var elapsedMs=0L; private set
  var peakCount=1; private set
  val pointerIds get()=starts.keys.joinToString(",")
  fun observe(id:Long,x:Float,y:Float,pressed:Boolean,time:Long) {
    if(pressed) starts.putIfAbsent(id,x to y)
    starts[id]?.let{ (sx,sy) ->
      maxDistancePx=maxOf(maxDistancePx,kotlin.math.hypot(x-sx,y-sy))
    }
    elapsedMs=maxOf(elapsedMs,time-startMillis)
  }
  fun concurrent(count:Int) { peakCount=maxOf(peakCount,count) }
  fun isTap(slopPx:Float,maxMillis:Long=300L):Boolean =
    starts.size==peakCount && elapsedMs<=maxMillis && maxDistancePx<=slopPx
}
