package vn.football.security;

import java.net.URI;
import java.nio.file.*;
import java.security.*;
import java.security.interfaces.*;
import java.security.spec.*;
import java.util.*;
import org.springframework.core.env.Environment;

public record AuthProperties(String mode, String origin, boolean secure, KeyPair keys) {
    static AuthProperties load(Environment env) throws Exception {
        boolean prod = env.matchesProfiles("prod | production");
        String mode = env.matchesProfiles("demo") ? "demo" : env.matchesProfiles("free") ? "free" : "real";
        String origin = env.getRequiredProperty("auth.origin");
        URI uri = URI.create(origin);
        boolean secure = "https".equals(uri.getScheme());
        if (uri.getHost() == null || uri.getUserInfo()!=null || !origin.equals(uri.getScheme()+"://"+uri.getAuthority())
            || (!secure && (prod || !"http".equals(uri.getScheme()) || !"localhost".equals(uri.getHost()))))
            throw new IllegalArgumentException("Invalid public origin");
        String privatePath = env.getRequiredProperty("auth.private-path");
        String publicPath = env.getRequiredProperty("auth.public-path");
        if (prod && (!privatePath.startsWith("/run/secrets/") || !publicPath.startsWith("/run/secrets/")
            || env.getRequiredProperty("spring.mail.host").equals("mailpit")))
            throw new IllegalArgumentException("Production secrets required");
        if(prod) {
            String host=env.getRequiredProperty("PUBLIC_HOST");
            if(mode.equals("demo") || !origin.equals("https://"+host) || !host.equals(uri.getHost())
                || !host.matches("[a-z0-9.-]+[.][a-z]{2,}")
                || !env.getRequiredProperty("spring.mail.host").matches("email-smtp[.][a-z0-9-]+[.]amazonaws[.]com")
                || !"587".equals(env.getRequiredProperty("spring.mail.port"))
                || !env.getRequiredProperty("auth.from").matches("[^\\s@]+@[^\\s@]+[.][^\\s@]+")
                || !privatePath.equals("/run/secrets/JWT_PRIVATE_KEY") || !publicPath.equals("/run/secrets/JWT_PUBLIC_KEY"))
                throw new IllegalArgumentException("Invalid production configuration");
            for(String key:List.of("spring.mail.username","spring.mail.password","spring.datasource.password","spring.flyway.password"))
                if(env.getRequiredProperty(key).isBlank()) throw new IllegalArgumentException("Empty production credential");
            for(String key:List.of("auth","starttls.enable","starttls.required","ssl.checkserveridentity"))
                if(!env.getProperty("spring.mail.properties.mail.smtp."+key,Boolean.class,false))
                    throw new IllegalArgumentException("Authenticated STARTTLS required");
        }
        var factory = KeyFactory.getInstance("RSA");
        var priv = (RSAPrivateKey)factory.generatePrivate(new PKCS8EncodedKeySpec(read(privatePath,"PRIVATE")));
        var pub = (RSAPublicKey)factory.generatePublic(new X509EncodedKeySpec(read(publicPath,"PUBLIC")));
        if (pub.getModulus().bitLength()<2048 || !pub.getModulus().equals(priv.getModulus()))
            throw new IllegalArgumentException("Invalid signing pair");
        return new AuthProperties(mode,origin,secure,new KeyPair(pub,priv));
    }

    static PublicKey previous(Environment env) throws Exception {
        var path=env.getProperty("auth.previous-public-path","");
        if(path.isBlank()) return null;
        if(env.matchesProfiles("prod | production") && !path.equals("/run/secrets/JWT_PREVIOUS_PUBLIC"))
            throw new IllegalArgumentException("Invalid previous key path");
        var key=(RSAPublicKey)KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(read(path,"PUBLIC")));
        if(key.getModulus().bitLength()<2048) throw new IllegalArgumentException("Invalid previous key");
        return key;
    }

    private static byte[] read(String path, String kind) throws Exception {
        var pem = Files.readString(Path.of(path)).replace("-----BEGIN "+kind+" KEY-----","")
            .replace("-----END "+kind+" KEY-----","").replaceAll("\\s","");
        return Base64.getDecoder().decode(pem);
    }

    public String cookieName() { return "football_" + mode; }
    public String selectorName() { return cookieName()+"_view"; }
    public String tokenName(java.util.UUID view) { return cookieName()+"_"+view; }
}
