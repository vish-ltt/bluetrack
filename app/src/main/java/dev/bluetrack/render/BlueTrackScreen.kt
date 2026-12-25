package dev.bluetrack.render
import android.Manifest
import android.os.Bundle
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
    while(true) { kotlinx.coroutines.delay(50); now=System.currentTimeMillis() }
   }
   val blue=Color(0xff087bea)
   Column(Modifier.fillMaxSize().background(Color.White).windowInsetsPadding(WindowInsets.safeDrawing)) {
    Column(Modifier.fillMaxWidth().height(100.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
     Canvas(Modifier.width(120.dp).height(36.dp)) {
      val y=size.height*.33f
      val start=8.dp.toPx(); val end=size.width-8.dp.toPx()
      for(i in 0..8) {
       val x=start+i*(end-start)/9
       drawLine(blue,Offset(x,y),Offset(x+6.dp.toPx(),y),2.dp.toPx())
      }
      drawLine(blue,Offset(end-6.dp.toPx(),y-4.dp.toPx()),Offset(end,y),2.dp.toPx())
      drawLine(blue,Offset(end-6.dp.toPx(),y+4.dp.toPx()),Offset(end,y),2.dp.toPx())
      drawCircle(Color.Black,3.dp.toPx(),Offset(start,y+9.dp.toPx()))
     }
     BasicText("BLUETRACK",style=TextStyle(color=blue,fontSize=28.sp,fontWeight=FontWeight.Bold,letterSpacing=2.sp))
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
     for(d in scene.dots) {
      val a=Analysis.alpha(now-d.timestamp)
      val p=project(d)
      if(d.id in scene.anchors) {
       val r=6.dp.toPx()
       val triangle=Path().apply { moveTo(p.x,p.y-r); lineTo(p.x+r,p.y+r); lineTo(p.x-r,p.y+r); close() }
       drawPath(triangle,blue.copy(alpha=a)); continue
      }
      val pulse=if(d.source in setOf("GPS","PEER","FUSED")) (12+3*kotlin.math.sin(now%2000/2000.0*2*Math.PI)).toFloat() else 9f
      drawCircle(blue.copy(alpha=.16f*a),pulse.dp.toPx(),p)
      drawCircle(blue.copy(alpha=a),4.5.dp.toPx(),p)
     }
     drawRect(Brush.verticalGradient(listOf(Color.White,Color.Transparent),0f,24.dp.toPx()),size=androidx.compose.ui.geometry.Size(size.width,24.dp.toPx()))
    }
   }
}
