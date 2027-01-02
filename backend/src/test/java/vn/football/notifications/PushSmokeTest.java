package vn.football.notifications;

import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.security.*;
import java.security.spec.ECGenParameterSpec;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import nl.martijndwars.webpush.*;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

class PushSmokeTest {
    private static KeyPair keys() throws Exception {
        Security.addProvider(new BouncyCastleProvider());
        var generator = KeyPairGenerator.getInstance("EC","BC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        return generator.generateKeyPair();
    }

    private static String publicKey(KeyPair pair) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(
            Utils.encode((org.bouncycastle.jce.interfaces.ECPublicKey)pair.getPublic()));
    }

    @Test void prepareEncryptedRequestOffline() throws Exception {
        var push = new PushService(keys(),"mailto:smoke@example.org");
        var note = new Notification("https://example.org/test",publicKey(keys()),
            Base64.getUrlEncoder().encodeToString(new byte[16]),"test".getBytes(UTF_8),60);
        var request = push.preparePost(note,Encoding.AES128GCM);
        assertTrue(request.containsHeader("Authorization"));
        assertTrue(request.getEntity().getContentLength()>4);
    }

    // Manual, loopback only. No keys or subscriptions are written to disk.
    @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="push.smoke",matches="true")
    @Test void browser() throws Exception {

        var pair = keys();
        var push = new PushService(pair,"mailto:smoke@example.org");
        int port = Integer.getInteger("push.port",18763);
        String host = "127.0.0.1:"+port;
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1",port),0);
        var done = new CompletableFuture<Boolean>();
        var started = new AtomicBoolean();
        boolean verifyDisplay = Boolean.getBoolean("push.verifyDisplay");
        var accepted = new CompletableFuture<Boolean>();
        String origin = "http://"+host;
        String nonce = UUID.randomUUID().toString();
        server.createContext("/", exchange -> {
            try (exchange) {
                var headers = exchange.getRequestHeaders();
                if (!host.equals(headers.getFirst("Host"))) {
                    exchange.sendResponseHeaders(403,-1);
                    return;
                }
                String path = exchange.getRequestURI().getPath();
                if ("POST".equals(exchange.getRequestMethod())) {
                    if (!origin.equals(headers.getFirst("Origin")) || !nonce.equals(headers.getFirst("X-Smoke"))) {
                        exchange.sendResponseHeaders(403,-1);
                        return;
                    }
                    if (path.equals("/missing") && verifyDisplay) {
                        exchange.sendResponseHeaders(204,-1);
                        done.complete(false);
                        return;
                    }
                    if (path.equals("/shown")) {
                        System.out.println("DISPLAY "+Instant.now());
                        exchange.sendResponseHeaders(204,-1);
                        return;
                    }
                    if (path.equals("/verified") && verifyDisplay && started.get()) {
                        System.out.println("VERIFIED "+Instant.now());
                        exchange.sendResponseHeaders(204,-1);
                        done.complete(true);
                        return;
                    }
                    if (path.equals("/clicked") && !verifyDisplay) {
                        exchange.sendResponseHeaders(204,-1);
                        done.complete(true);
                        return;
                    }
                    var sub = new JsonMapper().readTree(exchange.getRequestBody().readNBytes(8192));
                    String url = sub.path("endpoint").asString();
                    URI uri = URI.create(url);
                    if (!path.equals("/send") || !"https".equals(uri.getScheme()) || uri.getPort()!=-1 ||
                        uri.getUserInfo()!=null || !Set.of("fcm.googleapis.com","updates.push.services.mozilla.com",
                        "web.push.apple.com","wns2-par02p.notify.windows.com").contains(uri.getHost()) ||
                        !started.compareAndSet(false,true)) {
                        exchange.sendResponseHeaders(400,-1);
                        return;
                    }
                    var note = new Notification(url,sub.at("/keys/p256dh").asString(),sub.at("/keys/auth").asString(),
                            "Scoreboard".getBytes(UTF_8),60);
                    exchange.sendResponseHeaders(202,-1);
                    Thread.startVirtualThread(()->{
                        try {
                            Thread.sleep(15000);
                            System.out.println("SEND "+Instant.now());
                            int status = push.send(note,Encoding.AES128GCM).getStatusLine().getStatusCode();
                            System.out.println("PUSH STATUS "+status);
                            accepted.complete(status/100==2);
                            if(status/100!=2) done.complete(false);
                        } catch(Exception ex) {
                            System.out.println(ex.getClass().getSimpleName());
                            done.complete(false);
                        }
                    });
                    return;
                }
                boolean worker = path.equals("/sw.js");
                String content = worker ? """
                    const report=path=>fetch(path,{method:'POST',headers:{'X-Smoke':'NONCE'}})
                    self.onpush=e=>e.waitUntil((async()=>{
                      if(e.data?.text()!=='Scoreboard') return report('/missing')
                      const tabs=await clients.matchAll({type:'window',includeUncontrolled:true})
                      if(tabs.length) return self.registration.showNotification('Hãy đóng tab rồi thử lại')
                      await self.registration.showNotification('Scoreboard • T003',{tag:'T003-NONCE',requireInteraction:true,body:'Bấm để xác nhận đã nhận thông báo.'})
                      await report('/shown')
                      if (VERIFY_DISPLAY) {
                        let item
                        for(let i=0;i<10 && !item;i++){
                          const visible=await self.registration.getNotifications({tag:'T003-NONCE'})
                          item=visible.find(n=>n.title==='Scoreboard • T003')
                          if(!item) await new Promise(resolve=>setTimeout(resolve,300))
                        }
                        if(!item) return report('/missing')
                        item.close()
                        const sub=await self.registration.pushManager.getSubscription()
                        if(sub) await sub.unsubscribe().catch(()=>{})
                        await report('/verified')
                        await self.registration.unregister()
                      }
                    })())
                    self.onnotificationclick=e=>e.waitUntil((async()=>{
                      e.notification.close()
                      if(!e.notification.title.includes('T003'))return
                      await report('/clicked')
                      const s=await self.registration.pushManager.getSubscription()
                      if(s) await s.unsubscribe()
                      await self.registration.unregister()
                    })())
                    """ : """
                    <!doctype html><meta charset="utf-8"><title>Thử thông báo</title>
                    <main style="font:18px system-ui;max-width:34em;margin:10vh auto">
                    <h1>Scoreboard · T003</h1><p>Chỉ gửi một tin thử sau 15 giây. Khi nhận được, bấm vào thông báo để xác nhận.</p>
                    <button id="go">Cho phép và thử</button><p id="msg"></p></main>
                    <script>
                    go.onclick=async()=>{try{
                      go.disabled=true
                      if(await Notification.requestPermission()!=='granted')throw Error('Cần cấp quyền thông báo')
                      await navigator.serviceWorker.register('/sw.js')
                      const r=await navigator.serviceWorker.ready
                      const old=await r.pushManager.getSubscription()
                      if(old)await old.unsubscribe()
                      const s=await r.pushManager.subscribe({userVisibleOnly:true,applicationServerKey:'KEY'})
                      const res=await fetch('/send',{method:'POST',headers:{'X-Smoke':'NONCE'},body:JSON.stringify(s)})
                      if(!res.ok)throw Error('Hãy thử Chrome hoặc Firefox')
                      msg.textContent='Đóng tab này ngay, giữ trình duyệt chạy. Bấm vào thông báo khi nhận được.'
                    }catch(e){msg.textContent=e.message;go.disabled=false}}
                    </script>
                    """;
                byte[] body=content.replace("VERIFY_DISPLAY",Boolean.toString(verifyDisplay)).replace("NONCE",nonce).replace("KEY",publicKey(pair)).getBytes(UTF_8);
                exchange.getResponseHeaders().set("Content-Type",(worker?"application/javascript":"text/html")+"; charset=utf-8");
                exchange.getResponseHeaders().set("Cache-Control","no-store");
                exchange.sendResponseHeaders(200,body.length);
                exchange.getResponseBody().write(body);
            } catch(Exception ex) {
                System.out.println(ex.getClass().getSimpleName());
            }
        });
        server.start();
        try {
            System.out.println("OPEN "+origin);
            assertTrue(done.get(verifyDisplay ? 2 : 15,TimeUnit.MINUTES));
            assertTrue(accepted.get(30,TimeUnit.SECONDS));
        } finally { server.stop(1); }
    }
}
