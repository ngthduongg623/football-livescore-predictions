package vn.football.notifications;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.net.http.*;
import java.net.http.HttpRequest;
import java.security.Security;
import nl.martijndwars.webpush.*;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.stereotype.Component;
import org.springframework.context.annotation.Profile;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.*;

@Component
@Profile("sender")
@ConditionalOnProperty(name="football.push.enabled",havingValue="true")
@EnableScheduling
public class PushWorker {
    private final DeliveryRepository repo;
    private final PushService push;
    private final HttpClient http=HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
        .connectTimeout(Duration.ofSeconds(3)).build();
    PushWorker(DeliveryRepository repo,Environment env) throws Exception {
        this.repo=repo;
        Security.addProvider(new BouncyCastleProvider());
        push=new PushService(env.getRequiredProperty("football.push.public-key"),
            env.getRequiredProperty("football.push.private-key"),env.getRequiredProperty("football.push.subject"));
    }
    record Result(int code,long waitSeconds){}
    static long retry(String value,int attempt){
        if(value==null)return 1L<<Math.min(5,attempt);
        try{return Math.clamp(Long.parseLong(value),1,60);}
        catch(Exception e){
            try{return Math.clamp(Duration.between(Instant.now(),ZonedDateTime.parse(value,DateTimeFormatter.RFC_1123_DATE_TIME)).getSeconds()+1,1,60);}
            catch(Exception invalid){return 60;}
        }
    }
    Result send(Map<String,Object> row,String payload,Instant due,int attempt){
        String endpoint=(String)row.get("endpoint");
        if(!DeviceService.allowed(endpoint))return new Result(400,0);
        try{
            var enc=Base64.getUrlEncoder().withoutPadding();
            var note=new Notification(endpoint,enc.encodeToString((byte[])row.get("p256dh")),
                enc.encodeToString((byte[])row.get("auth")),payload.getBytes(java.nio.charset.StandardCharsets.UTF_8),60);
            var post=push.preparePost(note,Encoding.AES128GCM);
            byte[] body=post.getEntity().getContent().readAllBytes();
            long remaining=Duration.between(Instant.now(),due.plusSeconds(40)).toMillis();
            if(remaining<=0)return new Result(408,0);
            var request=HttpRequest.newBuilder(post.getURI()).timeout(Duration.ofMillis(Math.min(6000,remaining)))
                .POST(HttpRequest.BodyPublishers.ofByteArray(body));
            for(var header:post.getAllHeaders()){
                if(!Set.of("ttl","host","content-length","connection").contains(header.getName().toLowerCase(Locale.ROOT)))
                    request.header(header.getName(),header.getValue());
            }
            request.setHeader("Urgency","high");
            request.setHeader("TTL",Long.toString(20+remaining/1000));
            var response=http.send(request.build(),HttpResponse.BodyHandlers.discarding());
            return new Result(response.statusCode(),retry(response.headers().firstValue("Retry-After").orElse(null),attempt));
        }catch(Exception ignored){return new Result(503,retry(null,attempt));}
    }
    @Scheduled(fixedDelay=500)
    public void challenges(){
        for(int i=0;i<16;i++){
            String token=DeviceService.token();
            var rows=repo.database().queryForList("""
                update push_challenge c set dispatched=true,challenge_hash=? where device_id=(
                    select device_id from push_challenge where not dispatched and expires_at>now()
                    order by created_at limit 1 for update skip locked)
                returning endpoint,p256dh,auth,created_at
                """,DeviceService.hash(token));
            if(rows.isEmpty())return;
            var row=rows.getFirst();
            Instant created=((java.sql.Timestamp)row.get("created_at")).toInstant();
            NotificationMetrics.result(send(row,"{\"challenge\":\""+token+"\"}",created,1).code(),created);
        }
    }

    @Scheduled(fixedDelay=500)
    public void deliver(){
        dispatch(repo,(job,row)->send(row,"{\"id\":\""+job.id()+"\"}",job.due(),job.attempt()));
    }

    interface Transport { Result send(DeliveryRepository.Job job, Map<String,Object> row); }

    static void dispatch(DeliveryRepository repo,Transport transport){
        repo.database().update("update delivery set status='CANCELLED' where status in ('SENDING','PENDING') and deadline<=now()+interval '20 seconds'");
        try(var pool=java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()){
            var futures=new ArrayList<java.util.concurrent.Future<?>>();
            for(var job:repo.claim(128))futures.add(pool.submit(()->{
                var rows=repo.database().queryForList("""
                    select d.endpoint,d.p256dh,d.auth from delivery l join push_device d on d.id=l.device_id
                    where l.id=? and l.status='SENDING' and l.attempt=? and %s
                    """.formatted(DeliveryRepository.VALID),job.id(),job.attempt());
                var result=rows.isEmpty()?new Result(403,0):transport.send(job,rows.getFirst());
                NotificationMetrics.result(result.code(),job.due());
                repo.complete(job,result.code,result.waitSeconds);
            }));
            for(var future:futures){
                try{future.get();}
                catch(InterruptedException e){Thread.currentThread().interrupt();return;}
                catch(java.util.concurrent.ExecutionException e){
                    if(e.getCause() instanceof Error fatal)throw fatal;
                    NotificationMetrics.failure("worker");
                }
            }
        }
    }
}
