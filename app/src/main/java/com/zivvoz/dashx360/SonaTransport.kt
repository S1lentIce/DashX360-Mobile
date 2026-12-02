package com.zivvoz.dashx360

import java.net.URL
import javax.net.ssl.HttpsURLConnection
import java.io.ByteArrayOutputStream
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** SDK-managed requests only. Never logs or stores session keys, licence payloads or assets. */
object SonaTransport {
    private val worker=ThreadPoolExecutor(2,3,30,TimeUnit.SECONDS,ArrayBlockingQueue<Runnable>(32))
    @JvmStatic external fun complete(reply:Long,status:Int,bytes:ByteArray?)
    @JvmStatic fun enqueue(reply:Long,method:String,url:String,headers:Array<String>,body:ByteArray,timeout:Int):Boolean{
        return try{
            worker.execute{
                var status=0;var payload:ByteArray?=null
                var conn:HttpsURLConnection?=null
                try{
                    val u=URL(url)
                    require(u.protocol=="https"&&u.host.lowercase(java.util.Locale.ROOT) in setOf("360sona.com","www.360sona.com","test.360sona.com")&&u.userInfo==null&&(u.port==-1||u.port==443))
                    require(method=="GET"||method=="POST")
                    val c=u.openConnection() as HttpsURLConnection;conn=c
                    c.requestMethod=method;c.connectTimeout=timeout.coerceIn(3000,45000);c.readTimeout=c.connectTimeout;c.instanceFollowRedirects=false;c.useCaches=false
                    for(h in headers){
                        val i=h.indexOf(':');require(i>0&&h.length<=8192)
                        val name=h.substring(0,i);val value=h.substring(i+1).trim()
                        require(name.matches(Regex("[A-Za-z0-9-]+"))&&!value.contains('\r')&&!value.contains('\n'))
                        if(!name.equals("Host",true)&&!name.equals("Content-Length",true)&&!name.equals("Connection",true))c.setRequestProperty(name,value)
                    }
                    if(method=="POST"){c.doOutput=true;c.setFixedLengthStreamingMode(body.size);c.outputStream.use{it.write(body)}}
                    val response=c.responseCode
                    val stream=if(response in 200..299)c.inputStream else c.errorStream
                    payload=stream?.use{input->val out=ByteArrayOutputStream();val buf=ByteArray(32768);while(true){val n=input.read(buf);if(n<0)break;require(out.size()+n<=32*1024*1024);out.write(buf,0,n)};out.toByteArray()}?:ByteArray(0)
                    status=response
                }catch(_:Exception){status=0;payload=null}
                finally{conn?.disconnect();complete(reply,status,payload)}
            };true
        }catch(_:java.util.concurrent.RejectedExecutionException){false}
    }
}
