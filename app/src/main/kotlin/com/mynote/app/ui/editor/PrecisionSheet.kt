package com.mynote.app.ui.editor

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.mynote.app.data.*
import kotlin.math.*

internal fun clockwise(start:Float,end:Float)=((end-start)%360+360)%360
internal fun EditorUiState.alignBox(choice:Int,bounds:List<ObjectBoundsDp>,mode:ObjectAlignMode):ObjectBoundsDp?{
  if(mode==ObjectAlignMode.DISTRIBUTE_H||mode==ObjectAlignMode.DISTRIBUTE_V)return null
  val page=currentPage?:return null
  return when(choice){
    1->ObjectBoundsDp("page","page",page.id,0f,0f,page.totalWidthDp,page.totalHeightDp)
    2->bounds.firstOrNull{it.id==(selectedObjectId?.takeIf{it in selectedObjectIds}?:selectedObjectIds.lastOrNull())}
    else->null
  }
}

@Composable internal fun CalibrationSample(page:PageMeta,load:suspend ()->android.graphics.Bitmap,change:(Float?)->Unit){
  var show by remember{mutableStateOf(false)}
  TextButton({show=!show}){Text(if(show)"見本を閉じる" else "写真・PDFの2点をタップして校正")}
  if(!show)return
  var failed by remember{mutableStateOf(false)}
  val image by produceState<android.graphics.Bitmap?>(null,page.id){
    try{value=load()}catch(c:kotlinx.coroutines.CancellationException){throw c}
    catch(_:Exception){failed=true}catch(_:OutOfMemoryError){failed=true}
  }
  var pts by remember{mutableStateOf(listOf<Offset>())}
  Text(when(pts.size){0->"始点を選択";1->"終点を選択";else->"下の欄に実際の長さを入力してください"})
  image?.let{bitmap->
    Box(Modifier.fillMaxWidth().aspectRatio(page.totalWidthDp/page.totalHeightDp).pointerInput(page){
      detectTapGestures{p->
        val point=Offset(p.x/size.width,p.y/size.height)
        pts=if(pts.size==1)pts+point else listOf(point)
        val d=pts.last()-pts.first()
        change(hypot(d.x*page.totalWidthDp,d.y*page.totalHeightDp).takeIf{it>=2f})
      }
    }){
      Image(bitmap.asImageBitmap(),"図面",Modifier.fillMaxSize(),contentScale=androidx.compose.ui.layout.ContentScale.FillBounds)
      Canvas(Modifier.matchParentSize()){
        val p=pts.map{Offset(it.x*size.width,it.y*size.height)}
        p.forEach{drawCircle(Color.Red,4.dp.toPx(),it)}
        if(p.size==2)drawLine(Color.Red,p[0],p[1],2.dp.toPx())
      }
    }
  }?:Text(if(failed)"見本を開けません。ページに線を引いて校正できます" else "見本を準備中…")
}

@Composable internal fun PrecisionSheet(st:EditorUiState,vm:EditorViewModel,close:()->Unit){
  var from by remember{mutableStateOf(st.protractorAngleDeg.toString())}
  var to by remember{mutableStateOf("120")}
  var radius by remember{mutableStateOf(st.compassRadiusDp.toString())}
  var fixed by remember{mutableStateOf(st.radiusLocked)}
  var center by remember{mutableStateOf(if(st.isCompassVisible)st.compassCenterDp else st.protractorCenterDp)}
  val first=from.toFloatOrNull()?.takeIf{it in -360f..360f}
  val end=to.toFloatOrNull()?.takeIf{it in -360f..360f}
  val r=radius.toFloatOrNull()?.takeIf{it in 1f..5000f}
  val shapes=st.pageObjects.shapes
  val polygons=shapes.filter{it.type in listOf(ShapeType.POLYGON,ShapeType.PENTAGON,ShapeType.HEXAGON,ShapeType.TRIANGLE)}
  var poly by remember{mutableStateOf(polygons.find{it.id==st.selectedObjectId}?:polygons.lastOrNull())}
  val angle=clockwise(first?:0f,end?:0f)
  AlertDialog(close,title={Text("精密作図")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
    Text("右を0°として時計回り · 図形を選ぶと始点と基準線を合わせます")
    Row(Modifier.horizontalScroll(rememberScrollState())){
      TextButton({from=st.rulerAngleDeg.toString();center=Offset(st.rulerOriginXDp,st.rulerYDp)}){Text("定規の向き")}
      shapes.forEachIndexed{i,item->TextButton({
        center=Offset(item.x1,item.y1)
        val delta=Offset(item.x2,item.y2)-center
        from=Math.toDegrees(atan2(delta.y,delta.x).toDouble()).toFloat().toString()
        radius=delta.getDistance().toString()
        if(item in polygons)poly=item
      }){Text("${i+1} ${item.type.displayName}")}}
    }
    Row{
      OutlinedTextField(from,{from=it},Modifier.weight(1f),label={Text("開始°")},isError=first==null)
      OutlinedTextField(to,{to=it},Modifier.weight(1f),label={Text("終了°")},isError=end==null)
    }
    val color=MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(100.dp)){
      val a=size.minDimension*.45f
      val mid=this.center
      fun edge(t:Float):Offset{val rad=Math.toRadians(t.toDouble());return mid+Offset(cos(rad).toFloat()*a,sin(rad).toFloat()*a)}
      drawLine(color,mid,edge(first?:0f),3f)
      drawLine(color,mid,edge(end?:0f),3f)
      drawArc(color,first?:0f,angle,false,mid-Offset(a,a),Size(2*a,2*a),style=Stroke(4f))
    }
    Text("内角 %.1f°　外側 %.1f°".format(min(angle,360-angle),max(angle,360-angle)))
    OutlinedTextField(radius,{radius=it},label={Text("半径（dp）")},isError=r==null)
    TextButton({vm.computeLastDrawnSpanDp()?.let{radius=it.toString()}},enabled=vm.computeLastDrawnSpanDp()!=null){Text("最後の線の長さを使う")}
    SettingSwitch("半径を固定",fixed){fixed=!fixed}
    Row(Modifier.horizontalScroll(rememberScrollState())){
      listOf("分度器","コンパス","円を描く","円弧を描く").forEachIndexed{i,name->
        TextButton({vm.precisionTool(center,r?:st.compassRadiusDp,first?:0f,end?:0f,fixed,i);close()},
          enabled=first!=null && (i==0||r!=null) && (i!=3||end!=null&&angle>0)){Text(name)}
      }
    }
    poly?.let{p->
      HorizontalDivider()
      Text("頂点の編集 · 図形 ${shapes.indexOf(p)+1}")
      var points by remember(p){mutableStateOf(p.points.takeIf{it.size>=3}?:polygonPoints(when(p.type){ShapeType.TRIANGLE->3;ShapeType.HEXAGON->6;else->5}))}
      var k by remember(p){mutableIntStateOf(0)}
      Canvas(Modifier.fillMaxWidth().height(145.dp)){
        val xy=points.map{Offset(it.x*size.width,it.y*size.height)}
        xy.forEachIndexed{i,x->drawLine(color,x,xy[(i+1)%xy.size],3f);drawCircle(if(i==k)Color.Red else color,7f,x)}
      }
      Row{
        TextButton({points=points.filterIndexed{i,_->i!=k};k=0},enabled=points.size>3){Text("−1辺")}
        TextButton({k=(k+1)%points.size}){Text("頂点 ${k+1}/${points.size} ›")}
        TextButton({val a=points[k];val b=points[(k+1)%points.size];points=points.toMutableList().apply{add(k+1,NormalizedPoint((a.x+b.x)/2,(a.y+b.y)/2))};k++},enabled=points.size<24){Text("＋1辺")}
      }
      Slider(points[k].x,{points=points.toMutableList().apply{set(k,points[k].copy(x=it))}})
      Slider(points[k].y,{points=points.toMutableList().apply{set(k,points[k].copy(y=it))}})
      TextButton({vm.revisePolygon(p,points);close()}){Text("頂点の変更を保存")}
    }
  }},confirmButton={TextButton(close){Text("キャンセル")}})
}

@Composable internal fun DiagramCompare(state:EditorUiState){
  val shapes=state.pageObjects.shapes
  val strokes=state.layerStrokes[state.activeLayerId].orEmpty()
  val after by produceState<List<ShapeItem>?>(null,shapes,strokes){
    value=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default){
      val res=DiagramBeautifierAndPptxExporter.beautifyDiagramFromShapesAndStrokes(shapes,strokes,state.currentSlot.colorHex)
      res.nodes+res.connectors
    }
  }
  val page=state.currentPage?:return
  val color=MaterialTheme.colorScheme.primary
  Text("元の図形 ${shapes.size}件　→　清書候補 ${after?.size?:0}件")
  Row{
    listOf(shapes,after.orEmpty()).forEach{items->
      Canvas(Modifier.weight(1f).height(130.dp)){
        val scale=min(size.width/page.totalWidthDp,size.height/page.totalHeightDp)
        items.forEach{sh->
          val a=Offset(sh.x1,sh.y1)*scale;val b=Offset(sh.x2,sh.y2)*scale
          if(sh.type in listOf(ShapeType.LINE,ShapeType.ARROW,ShapeType.DOUBLE_ARROW))drawLine(color,a,b,2f)
          else drawRect(color,Offset(min(a.x,b.x),min(a.y,b.y)),Size(abs(b.x-a.x),abs(b.y-a.y)),style=Stroke(2f))
        }
      }
    }
  }
  Text("配置の見本 · 文字・図形・接続線を編集可能。写真、背景、未変換の筆跡は図解PPTXの対象外です。")
}
