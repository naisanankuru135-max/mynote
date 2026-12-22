package com.mynote.app.ui.editor

internal data class MeasuredSum(val expression:String,val unit:String,val total:String)
private val scales=mapOf(
  "mm" to ("長さ" to "0.001"),"cm" to ("長さ" to "0.01"),"m" to ("長さ" to "1"),"km" to ("長さ" to "1000"),
  "g" to ("重さ" to "1"),"kg" to ("重さ" to "1000"),"mg" to ("重さ" to "0.001"),
  "秒" to ("時間" to "1"),"分" to ("時間" to "60"),"時間" to ("時間" to "3600")
)
private val part=Regex("""([+-]?(?:[0-9]+\.?[0-9]*|\.[0-9]+))([a-z]+|秒|分|時間)""")

internal fun measuredSum(raw:String):MeasuredSum {
  val input=raw.replace(" ","").replace("−","-")
  require(input.length in 1..96) {"96文字までで入力してください"}
  val matches=part.findAll(input).toList()
  require(matches.size>=2 && matches.joinToString(""){it.value}==input &&
    matches.drop(1).all { it.value.first() in "+-" }) {"単位付きの足し算・引き算を入力してください"}
  val unit=matches.first().groupValues[2]
  val (kind,base)=requireNotNull(scales[unit]) {"長さ・重さ・時間に対応しています"}
  val normalized=matches.map {
    val (type,factor)=requireNotNull(scales[it.groupValues[2]]) {"未対応の単位です"}
    require(kind==type) {"${kind}と${type}は足し引きできません"}
    it.groupValues[1].toBigDecimal().multiply(factor.toBigDecimal()).divide(base.toBigDecimal(),12,java.math.RoundingMode.HALF_UP)
  }
  return MeasuredSum(normalized.mapIndexed {i,num->(if(i>0 && num.signum()>=0) "+" else "")+num.stripTrailingZeros().toPlainString()}.joinToString(""),
    unit,normalized.reduce {a,b->a+b}.stripTrailingZeros().toPlainString())
}
