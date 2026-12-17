package com.social.videoservice;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.regions.providers.AwsRegionProvider;
import software.amazon.awssdk.services.s3.S3Client;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class S3DiagnosticTest {

    @Autowired
    private S3Client s3Client;

    @Autowired
    private AwsCredentialsProvider credentialsProvider;

    @Autowired
    private AwsRegionProvider regionProvider;

    @Value("${aws.s3.bucket-name}")
    private String configuredBucket;

    @Test
    void listBucketsOwnedByTheseCredentials() {
        System.out.println("### CONFIGURED BUCKET = [" + configuredBucket + "]");
        System.out.println("### RESOLVED REGION   = [" + regionProvider.getRegion() + "]");
        String keyId = credentialsProvider.resolveCredentials().accessKeyId();
        System.out.println("### ACCESS KEY ID     = length " + keyId.length()
                + ", ends with [" + keyId.substring(Math.max(0, keyId.length() - 4)) + "]"
                + ", starts with [" + keyId.substring(0, Math.min(4, keyId.length())) + "]");
        try {
            s3Client.headBucket(b -> b.bucket(configuredBucket));
            System.out.println("### HEAD BUCKET: OK - bucket exists and is readable by these credentials");
        } catch (Exception e) {
            System.out.println("### HEAD BUCKET FAILED: " + e.getClass().getSimpleName()
                    + " -> " + firstLine(e.getMessage()));
        }
        try {
            var buckets = s3Client.listBuckets().buckets();
            System.out.println("### THIS ACCOUNT OWNS " + buckets.size() + " BUCKET(S):");
            buckets.forEach(b -> System.out.println("###   - " + b.name()));
        } catch (Exception e) {
            System.out.println("### LIST BUCKETS FAILED (expected without s3:ListAllMyBuckets): "
                    + e.getClass().getSimpleName() + " -> " + firstLine(e.getMessage()));
        }
    }

    private static String firstLine(String message) {
        return message == null ? "(no message)" : message.split("\\R", 2)[0];
    }
}
