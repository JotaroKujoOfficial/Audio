package com.audiostudio.mobile

import android.content.ContentResolver
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import kotlin.math.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { StudioScreen(contentResolver) }
    }
}

@Composable
private fun StudioScreen(resolver: ContentResolver) {
    val scope = rememberCoroutineScope()
    var audio by remember { mutableStateOf<PcmAudio?>(null) }
    var processed by remember { mutableStateOf<ShortArray?>(null) }
    var report by remember { mutableStateOf<AudioReport?>(null) }
    var status by remember { mutableStateOf("Импортируй WAV-файл для начала анализа.") }
    var profile by remember { mutableStateOf("Видео") }
    var strength by remember { mutableFloatStateOf(0.35f) }
    var busy by remember { mutableStateOf(false) }

    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            busy = true; status = "Читаю аудиофайл…"
            try {
                val loaded = withContext(Dispatchers.IO) { WavIO.read(resolver, uri) }
                audio = loaded
                processed = null
                report = withContext(Dispatchers.Default) { Analyzer.analyze(loaded) }
                status = "Анализ завершён. Исходник сохранён без изменений."
            } catch (e: Exception) { status = "Не удалось открыть файл: ${e.message}" }
            busy = false
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/wav")) { uri ->
        if (uri != null) scope.launch {
            val src = audio
            val samples = processed
            if (src != null && samples != null) {
                busy = true
                try {
                    withContext(Dispatchers.IO) { WavIO.write(resolver, uri, src.copy(samples = samples)) }
                    status = "Обработанный WAV экспортирован."
                } catch (e: Exception) { status = "Ошибка экспорта: ${e.message}" }
                busy = false
            }
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Color(0xFF72E0C0), background = Color(0xFF0B1014),
        surface = Color(0xFF151D23), onSurface = Color(0xFFEAF1F4)
    )) {
        Column(Modifier.fillMaxSize().background(Color(0xFF0B1014)).verticalScroll(rememberScrollState()).padding(18.dp)) {
            Text("AUDIO STUDIO", color=Color(0xFF72E0C0), fontSize=13.sp, letterSpacing=3.sp)
            Text("Voice Lab", color=Color.White, fontSize=32.sp)
            Text("Локальная диагностика и обработка аудио", color=Color(0xFF9EADB5))
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Button(onClick={ import.launch(arrayOf("audio/wav","audio/x-wav","audio/*")) }, enabled=!busy, modifier=Modifier.weight(1f)) { Text("Импорт аудио") }
                OutlinedButton(onClick={
                    val src=audio
                    if(src!=null) scope.launch {
                        busy=true; status="Применяю DSP-цепочку…"
                        processed=withContext(Dispatchers.Default) { Processor.process(src, profile, strength) }
                        status="Обработка завершена. Прослушай и сравни с оригиналом."
                        busy=false
                    }
                }, enabled=audio!=null && !busy, modifier=Modifier.weight(1f)) { Text("Обработать") }
            }
            Spacer(Modifier.height(14.dp))
            Panel {
                Text("ПРОФИЛЬ ОБРАБОТКИ", color=Color(0xFF72E0C0), fontSize=12.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    listOf("Видео","Подкаст","Вокал","Чистый голос").forEach {
                        FilterChip(selected=profile==it,onClick={profile=it},label={Text(it,fontSize=11.sp)})
                    }
                }
                Text("Интенсивность: ${(strength*100).roundToInt()}%")
                Slider(value=strength,onValueChange={strength=it},valueRange=0f..1f)
            }
            Spacer(Modifier.height(12.dp))
            Panel {
                Text("СОСТОЯНИЕ ПРОЕКТА", color=Color(0xFF72E0C0), fontSize=12.sp)
                Text(status)
                if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                audio?.let { Text("${it.sampleRate} Hz  •  ${it.channels} канал(а)  •  ${"%.1f".format(it.durationSeconds)} сек.") }
            }
            Spacer(Modifier.height(12.dp))
            report?.let { r ->
                Panel {
                    Text("ОТЧЁТ АНАЛИЗА", color=Color(0xFF72E0C0), fontSize=12.sp)
                    Metric("Пиковый уровень", "%.1f dBFS".format(r.peakDb))
                    Metric("Средний RMS", "%.1f dBFS".format(r.rmsDb))
                    Metric("Клиппинг", "${r.clippedPercent} %")
                    Metric("Оценка динамики", "%.1f dB".format(r.dynamicDb))
                    Metric("DC offset", "%.4f".format(r.dcOffset))
                    Text(r.note, color=Color(0xFFB8C6CC), fontSize=12.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("СПЕКТРАЛЬНЫЙ СРЕЗ", color=Color(0xFF72E0C0), fontSize=11.sp)
                    Spectrum(r.bands)
                }
            }
            Spacer(Modifier.height(12.dp))
            Panel {
                Text("ЭКСПОРТ", color=Color(0xFF72E0C0), fontSize=12.sp)
                Text("Экспорт доступен после обработки. Формат: PCM WAV, исходная частота и число каналов.")
                Spacer(Modifier.height(8.dp))
                Button(onClick={export.launch("AudioStudio_processed.wav")},enabled=processed!=null && !busy) { Text("Сохранить WAV") }
                Text("Примечание: текущая версия принимает PCM WAV. Поддержка MP3/AAC, мониторинг микрофона и продвинутые нейросетевые модели — следующие этапы.",fontSize=11.sp,color=Color(0xFF9EADB5))
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(Color(0xFF151D23),RoundedCornerShape(18.dp)).padding(16.dp), content=content)
}
@Composable private fun Metric(name:String,value:String) {
    Row(Modifier.fillMaxWidth().padding(vertical=4.dp),horizontalArrangement=Arrangement.SpaceBetween) {
        Text(name,color=Color(0xFFB8C6CC),fontSize=13.sp); Text(value,color=Color.White,fontSize=13.sp)
    }
}
@Composable private fun Spectrum(bands:FloatArray) {
    Canvas(Modifier.fillMaxWidth().height(100.dp)) {
        if(bands.isEmpty()) return@Canvas
        val gap=4f; val bar=(size.width-gap*(bands.size-1))/bands.size
        bands.forEachIndexed { i,v ->
            val h=(v.coerceIn(0f,1f)*size.height)
            drawRoundRect(Color(0xFF72E0C0), androidx.compose.ui.geometry.Offset(i*(bar+gap),size.height-h), androidx.compose.ui.geometry.Size(bar,h),cornerRadius=androidx.compose.ui.geometry.CornerRadius(4f))
        }
    }
}

data class PcmAudio(val sampleRate:Int,val channels:Int,val samples:ShortArray) {
    val durationSeconds:Double get()=samples.size.toDouble()/channels/sampleRate
}
data class AudioReport(val peakDb:Double,val rmsDb:Double,val clippedPercent:Double,val dynamicDb:Double,val dcOffset:Double,val bands:FloatArray,val note:String)

object WavIO {
    fun read(resolver:ContentResolver,uri:Uri):PcmAudio {
        val bytes=resolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Пустой файл")
        require(bytes.size>=44 && String(bytes,0,4)=="RIFF" && String(bytes,8,4)=="WAVE") { "Нужен WAV RIFF." }
        var p=12; var fmt:IntArray?=null; var data:ByteArray?=null
        while(p+8<=bytes.size) {
            val id=String(bytes,p,4); val size=u32(bytes,p+4).toInt().coerceAtLeast(0)
            val start=p+8; if(start+size>bytes.size) break
            if(id=="fmt ") {
                val encoding=u16(bytes,start); val channels=u16(bytes,start+2); val rate=u32(bytes,start+4).toInt()
                val bits=u16(bytes,start+14); fmt=intArrayOf(encoding,channels,rate,bits)
            } else if(id=="data") data=bytes.copyOfRange(start,start+size)
            p=start+size+(size and 1)
        }
        val f=fmt ?: error("Нет WAV fmt chunk"); val d=data ?: error("Нет WAV data chunk")
        require(f[0]==1 && f[3]==16) { "Поддерживается PCM WAV 16-bit. Float/24-bit пока не поддерживается." }
        require(f[1] in 1..2 && f[2] in 8000..192000) { "Неподдерживаемые каналы или частота." }
        val count=d.size/2; val out=ShortArray(count)
        for(i in 0 until count) out[i]=((d[i*2].toInt() and 255) or (d[i*2+1].toInt() shl 8)).toShort()
        return PcmAudio(f[2],f[1],out)
    }
    fun write(resolver:ContentResolver,uri:Uri,a:PcmAudio) {
        val out=resolver.openOutputStream(uri) ?: error("Не удалось создать файл")
        out.use { s ->
            val dataSize=a.samples.size*2; val header=ByteArray(44)
            putAscii(header,0,"RIFF"); put32(header,4,36+dataSize); putAscii(header,8,"WAVE")
            putAscii(header,12,"fmt "); put32(header,16,16); put16(header,20,1); put16(header,22,a.channels)
            put32(header,24,a.sampleRate); put32(header,28,a.sampleRate*a.channels*2); put16(header,32,a.channels*2); put16(header,34,16)
            putAscii(header,36,"data"); put32(header,40,dataSize); s.write(header)
            val buf=ByteArray(8192); var idx=0
            while(idx<a.samples.size) {
                val n=min(4096,a.samples.size-idx)
                for(j in 0 until n) { val v=a.samples[idx+j].toInt(); buf[j*2]=v.toByte(); buf[j*2+1]=(v shr 8).toByte() }
                s.write(buf,0,n*2); idx+=n
            }
        }
    }
    private fun u16(b:ByteArray,p:Int)= (b[p].toInt() and 255) or ((b[p+1].toInt() and 255) shl 8)
    private fun u32(b:ByteArray,p: Int)= (b[p].toLong() and 255) or ((b[p+1].toLong() and 255) shl 8) or ((b[p+2].toLong() and 255) shl 16) or ((b[p+3].toLong() and 255) shl 24)
    private fun putAscii(b:ByteArray,p:Int,s:String) { s.toByteArray().copyInto(b,p) }
    private fun put16(b:ByteArray,p:Int,v:Int) { b[p]=v.toByte(); b[p+1]=(v shr 8).toByte() }
    private fun put32(b:ByteArray,p:Int,v:Int) { for(i in 0..3)b[p+i]=(v shr (8*i)).toByte() }
}

object Analyzer {
    fun analyze(a:PcmAudio):AudioReport {
        val x=a.samples; if(x.isEmpty()) error("Пустая дорожка")
        var peak=0.0; var sum=0.0; var dc=0.0; var clipped=0
        val magnitudes=DoubleArray(x.size)
        for(i in x.indices) {
            val v=x[i]/32768.0; val av=kotlin.math.abs(v); magnitudes[i]=av
            if(av>peak) peak=av; sum+=v*v; dc+=v
            if(av>=0.99997) clipped++
        }
        val rms=sqrt(sum/x.size); val peakDb=db(peak); val rmsDb=db(rms)
        val sorted=magnitudes.sorted(); val p99=sorted[(sorted.size*.99).toInt().coerceIn(0,sorted.lastIndex)]
        val dynamic=20*log10(max(peak,1e-9)/max(rms,1e-9))
        val mono=downmix(a)
        val bands=spectrumBands(mono)
        val note=buildString {
            if(clipped>0) append("Есть цифровые пики/клиппинг; восстановить срезанную форму нельзя. ")
            if(rmsDb < -35) append("Средний уровень низкий: проверь расстояние до микрофона. ")
            if(dynamic>22) append("Большой разрыв между пиками и средним уровнем; может помочь мягкая компрессия. ")
            if(clipped==0 && rmsDb>=-35 && dynamic<=22) append("Явных проблем по базовым метрикам не обнаружено. ")
            append("Спектр рассчитан по короткому фрагменту; он не определяет модель микрофона и сам по себе не измеряет качество тембра.")
        }
        return AudioReport(peakDb,rmsDb,clipped*100.0/x.size,dynamic,dc/x.size,bands,note)
    }
    fun spectrumBands(x:FloatArray):FloatArray {
        val n=min(2048,x.size).takeHighestOneBit().coerceAtLeast(256)
        val re=DoubleArray(n); val im=DoubleArray(n)
        val start=max(0,(x.size-n)/2)
        for(i in 0 until n) { val w=0.5-0.5*cos(2*PI*i/(n-1)); re[i]=x[start+i]*w }
        var j=0
        for(i in 1 until n) {
            var bit=n shr 1
            while(j and bit != 0) { j=j xor bit; bit=bit shr 1 }
            j=j xor bit
            if(i<j) { val t=re[i]; re[i]=re[j]; re[j]=t }
        }
        var len=2
        while(len<=n) {
            val ang=-2*PI/len; val wr=cos(ang); val wi=sin(ang)
            var base=0
            while(base<n) {
                var ur=1.0; var ui=0.0
                for(k in 0 until len/2) {
                    val even=base+k; val odd=even+len/2
                    val tr=ur*re[odd]-ui*im[odd]; val ti=ur*im[odd]+ui*re[odd]
                    re[odd]=re[even]-tr; im[odd]=im[even]-ti
                    re[even]+=tr; im[even]+=ti
                    val nr=ur*wr-ui*wi; ui=ur*wi+ui*wr; ur=nr
                }; base+=len
            }; len*=2
        }
        val raw=FloatArray(32)
        val maxBin=n/2
        for(i in 1..maxBin) {
            val hz=i.toFloat()/n
            val band=(ln(1+i.toDouble())/ln(1+maxBin.toDouble())*31).toInt().coerceIn(0,31)
            raw[band]=max(raw[band],sqrt(re[i]*re[i]+im[i]*im[i]).toFloat())
        }
        val mx=(raw.maxOrNull()?:1f).coerceAtLeast(1e-9f)
        return FloatArray(32){(raw[it]/mx).pow(.55f)}
    }
    private fun db(v:Double)=20*log10(max(v,1e-9))
    private fun downmix(a:PcmAudio):FloatArray {
        val n=a.samples.size/a.channels
        return FloatArray(n){i -> if(a.channels==1) a.samples[i]/32768f else (a.samples[i*2]+a.samples[i*2+1])/65536f}
    }
}

object Processor {
    fun process(a:PcmAudio,profile:String,strength:Float):ShortArray {
        val ch=a.channels; val n=a.samples.size
        val x=FloatArray(n){a.samples[it]/32768f}
        val intensity=.25f+strength*.75f
        val hp=when(profile) { "Вокал"->65f; "Подкаст"->85f; "Чистый голос"->95f; else->75f }
        val lp=when(profile) { "Вокал"->16000f; "Подкаст"->14500f; "Чистый голос"->13500f; else->16000f }
        val rc=1f/(2f*PI.toFloat()*hp); val dt=1f/a.sampleRate; val alpha=rc/(rc+dt)
        val out=FloatArray(n); val prevX=FloatArray(ch); val prevY=FloatArray(ch)
        // DC/high-pass removal, conservative low-pass and soft-knee compression.
        for(i in 0 until n) {
            val c=i%ch
            var y=alpha*(prevY[c]+x[i]-prevX[c]); prevX[c]=x[i]; prevY[c]=y
            // One-pole low-pass; disabled near Nyquist.
            if(lp < a.sampleRate*.45f) {
                val aa=exp((-2*PI*lp/a.sampleRate).toDouble()).toFloat()
                prevY[c]=y
                y=(1-aa)*y+aa*(if(i>=ch) out[i-ch] else 0f)
            }
            val threshold=0.42f-(intensity*.12f)
            val mag=abs(y)
            if(mag>threshold) y=(threshold+(mag-threshold)*.48f)*sign(y)
            out[i]=y
        }
        val peak=(out.maxOfOrNull{abs(it)}?:1f).coerceAtLeast(.0001f)
        val target=.89f
        val gain=min(target/peak,1.8f)
        return ShortArray(n) { i ->
            val v=(out[i]*gain).coerceIn(-.98f,.98f)
            (v*32767f).roundToInt().toShort()
        }
    }
}
