package com.mynote.app.ui.editor

import androidx.compose.runtime.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mynote.app.data.AppSettings

internal fun inEvening(hour:Int,start:Int,end:Int) =
  if(start<end) hour in start until end else hour>=start || hour<end

@Composable
internal fun PaperShade(settings:AppSettings) {
  if(!settings.eveningEnabled && !settings.eyeCareFilterEnabled) return
  val scheduled=if(settings.eveningEnabled) {
    val hour by produceState(java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) {
      while(true) {
        val now=System.currentTimeMillis()
        kotlinx.coroutines.delay(60000-now%60000)
        value=java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
      }
    }
    inEvening(hour,settings.eveningFrom,settings.eveningTo)
  } else false
  if(scheduled || settings.eyeCareFilterEnabled) {
    Box(Modifier.fillMaxSize().background(Color(0xffffb74d).copy(alpha=settings.eyeCareStrength.coerceIn(0f,.55f)))
      .background(Color.Black.copy(alpha=if(scheduled) settings.eveningDim.coerceIn(0f,.45f) else 0f)))
  }
}

@Composable
internal fun EveningOptions(s:AppSettings,save:((AppSettings)->AppSettings)->Unit) {
  DefaultSwitch("時間帯で温色・減光",s.eveningEnabled,false){ save { it.copy(eveningEnabled=!it.eveningEnabled) } }
  if(s.showsOption("settings.dimming")){
    val ctx=androidx.compose.ui.platform.LocalContext.current
    Row {
      listOf(true,false).forEach { start ->
        val hour=if(start)s.eveningFrom else s.eveningTo
        TextButton({
          android.app.TimePickerDialog(ctx,{_,h,_->save { if(start)it.copy(eveningFrom=h) else it.copy(eveningTo=h) }},hour,0,true).show()
        }){Text((if(start)"開始 " else "終了 ")+hour+"時")}
      }
    }
    Text("毎時00分に切替・同じ時刻なら終日。手動の温色は時間外も有効です。")
    SettingLevel("夜間の減光",s.eveningDim,0f..0.45f,.12f){level->save{it.copy(eveningDim=level)}}
    Box(Modifier.fillMaxWidth().height(52.dp).background(Color.White)){
      Text("  用紙の見本　あいう ABC",color=Color.Black)
      PaperShade(s.copy(eveningFrom=0,eveningTo=0))
    }
    Text("編集画面と画面ミラーに反映。PDF・画像・発表用の別画面には付きません。")
  }
  Text("電子ペーパーでは「表示・移動」のE-Inkで高コントラストと動きの抑制を試せます。解除で元の配色に戻ります。")
}
