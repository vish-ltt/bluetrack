package dev.bluetrack.render
import android.Manifest
import android.os.Bundle
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.PathEffect
import kotlin.math.hypot
import java.util.Locale
import dev.bluetrack.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bluetrack.map.*
import dev.bluetrack.service.TrackingService

import dev.bluetrack.analysis.Analysis

@Composable fun BlueTrackScreen() {
   val scene by MapStore.frames.collectAsState()
   var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
   LaunchedEffect(Unit) {
    while(true) { kotlinx.coroutines.delay(16); now=System.currentTimeMillis() }
   }
   val blue=Color(0xff0066ff)
   Column(Modifier.fillMaxSize().background(Color.White).windowInsetsPadding(WindowInsets.safeDrawing)) {
    Box(Modifier.fillMaxWidth().height(108.dp), contentAlignment=Alignment.Center) {
     Image(painterResource(R.drawable.bluetrack_logo), contentDescription="BlueTrack",
      modifier=Modifier.width(150.dp).height(94.dp), contentScale=ContentScale.Fit)
    }
    Canvas(Modifier.fillMaxSize()) {
     val center=Offset(size.width/2,size.height/2)
     val maxX=scene.dots.maxOfOrNull { kotlin.math.abs(it.x) } ?: 0.0
     val maxY=scene.dots.maxOfOrNull { kotlin.math.abs(it.y) } ?: 0.0
     val scale=minOf(3.0, size.width*.44/maxOf(1.0,maxX),size.height*.44/maxOf(1.0,maxY))
     fun project(d:Dot)=center+Offset((d.x*scale).toFloat(),(-d.y*scale).toFloat())
     for(t in scene.trails) {
      val a=Analysis.alpha(now-t.dot.timestamp)
      val tint=lerp(Color(0xff9ca3af),Color(0xffed783b),t.congestion)
      drawCircle(tint.copy(alpha=a*.7f),1.8.dp.toPx(),project(t.dot))
     }
     for(d in scene.distortion) drawCircle(Color.Black.copy(alpha=Analysis.alpha(now-d.timestamp)),2.dp.toPx(),project(d))
     val own=scene.dots.find { it.id=="phone" }
     val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
      color=android.graphics.Color.DKGRAY
      textSize=11.dp.toPx()
      textAlign=android.graphics.Paint.Align.CENTER
     }
     fun label(d:Dot,p:Offset) {
      val ref=own ?: return
      val meters=hypot(d.x-ref.x,d.y-ref.y)
      val text=String.format(Locale.US,"%.0f m",meters)
      drawContext.canvas.nativeCanvas.drawText(text,p.x,p.y-15.dp.toPx(),paint)
     }
     // RSSI gives a range, not a direction. A dashed circle represents the
     // possible distance from the phone until a real position is available.
     run {
      val centerPoint=own?.let { project(it) } ?: center
      val ranges=scene.proximity.filter { now-it.time in 0..10000 }.sortedBy { it.distance }.take(6)
      for((index,r) in ranges.withIndex()) {
       val radius=(r.distance*scale).toFloat()
       if(radius<5.dp.toPx() || radius>maxOf(size.width,size.height)) continue
       drawCircle(blue.copy(alpha=.4f),radius,centerPoint,
        style=Stroke(width=1.dp.toPx(),pathEffect=PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(),4.dp.toPx()))))
       val angle=0.35+index*0.42
       val x=centerPoint.x+(radius*kotlin.math.cos(angle)).toFloat()
       val y=centerPoint.y-(radius*kotlin.math.sin(angle)).toFloat()
       drawContext.canvas.nativeCanvas.drawText(String.format(Locale.US,"~%.0f m",r.distance),x,y,paint)
      }
     }
     for(d in scene.dots) {
      val a=Analysis.alpha(now-d.timestamp)
      val p=project(d)
      val dotColor=if(d.id=="phone") Color(0xff16a34a) else blue
      if(d.id in scene.anchors) {
       val r=6.dp.toPx()
       val triangle=Path().apply { moveTo(p.x,p.y-r); lineTo(p.x+r,p.y+r); lineTo(p.x-r,p.y+r); close() }
       drawPath(triangle,dotColor.copy(alpha=a)); label(d,p); continue
      }
      val pulse=if(d.source in setOf("GPS","PEER","FUSED")) (12+3*kotlin.math.sin(now%2000/2000.0*2*Math.PI)).toFloat() else 9f
      drawCircle(dotColor.copy(alpha=.10f*a),pulse.dp.toPx(),p)
      drawCircle(dotColor.copy(alpha=.32f*a),pulse.dp.toPx(),p,style=Stroke(width=1.dp.toPx()))
      drawCircle(dotColor.copy(alpha=a),4.5.dp.toPx(),p)
      label(d,p)
     }
     drawRect(Brush.verticalGradient(listOf(Color.White,Color.Transparent),0f,24.dp.toPx()),size=androidx.compose.ui.geometry.Size(size.width,24.dp.toPx()))
    }
   }
}

