package dev.guacandroid

import android.content.SharedPreferences
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable internal fun SessionConfirmation(title:String,body:String,confirm:String,cancel:()->Unit,accept:()->Unit) {
    AlertDialog(onDismissRequest=cancel,containerColor=MaterialTheme.colorScheme.surface,
        shape=RoundedCornerShape(24.dp),tonalElevation=0.dp,
        title={Text(title,style=MaterialTheme.typography.titleLarge)},
        text={Text(body,style=MaterialTheme.typography.bodyMedium)},
        confirmButton={Button(onClick=accept,shape=RoundedCornerShape(8.dp),modifier=Modifier.heightIn(min=48.dp)){Text(confirm)}},
        dismissButton={OutlinedButton(onClick=cancel,shape=RoundedCornerShape(8.dp),modifier=Modifier.heightIn(min=48.dp)){Text("Cancel")}})
}

/** Safe overlay only: these insets never reduce the WebView's viewport. */
@Composable internal fun FloatingControl(prefs:SharedPreferences,open:()->Unit) {
    var corner by remember{mutableIntStateOf(prefs.getInt("corner",3).coerceIn(0,3))}
    var fraction by remember{mutableFloatStateOf(prefs.getFloat("edge-y",if(corner>=2)1f else 0f).coerceIn(0f,1f))}
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.mandatorySystemGestures))) {
        val density=LocalDensity.current
        val size=with(density){48.dp.toPx()};val margin=with(density){4.dp.toPx()};val magnet=with(density){48.dp.toPx()}
        val maxX=(constraints.maxWidth-size-margin).coerceAtLeast(margin);val maxY=(constraints.maxHeight-size-margin).coerceAtLeast(margin)
        var position by remember{mutableStateOf(Offset.Zero)}
        var dragging by remember{mutableStateOf(false)}
        fun save(right:Boolean,y:Float){
            fraction=y.coerceIn(0f,1f);corner=(if(right)1 else 0)+(if(fraction>=.5f)2 else 0)
            prefs.edit().putInt("corner",corner).putFloat("edge-y",fraction).apply()
            position=Offset(if(right)maxX else margin,margin+(maxY-margin)*fraction)
        }
        LaunchedEffect(maxX,maxY,corner,fraction){position=Offset(if(corner%2==1)maxX else margin,margin+(maxY-margin)*fraction)}
        Surface(onClick=open,shape=CircleShape,color=MaterialTheme.colorScheme.primaryContainer.copy(alpha=if(dragging)1f else .58f),shadowElevation=0.dp,
            modifier=Modifier.offset{IntOffset(position.x.roundToInt(),position.y.roundToInt())}.size(48.dp).systemGestureExclusion()
                .semantics{contentDescription="Session controls";customActions=listOf("Top left","Top right","Bottom left","Bottom right").mapIndexed{i,label->CustomAccessibilityAction("Move to $label"){save(i%2==1,if(i>=2)1f else 0f);true}}}
                .pointerInput(maxX,maxY){detectDragGestures(
                    onDragStart={dragging=true},
                    onDragEnd={dragging=false;val y=when{position.y-margin<magnet->0f;maxY-position.y<magnet->1f;else->(position.y-margin)/(maxY-margin).coerceAtLeast(1f)};save(position.x>(maxX+margin)/2,y)},
                    onDragCancel={dragging=false;position=Offset(if(corner%2==1)maxX else margin,margin+(maxY-margin)*fraction)}
                ){change,amount->change.consume();position=Offset((position.x+amount.x).coerceIn(margin,maxX),(position.y+amount.y).coerceIn(margin,maxY))}}) {
            val color=MaterialTheme.colorScheme.onPrimaryContainer
            Canvas(Modifier.fillMaxSize().padding(14.dp)){for(y in listOf(.2f,.5f,.8f))drawLine(color,Offset(0f,this.size.height*y),Offset(this.size.width,this.size.height*y),strokeWidth=2.dp.toPx())}
        }
    }
}
