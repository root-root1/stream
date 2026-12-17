package com.social.encodingservice.service;

import com.social.encodingservice.event.VideoEncodedEvent;
import com.social.encodingservice.event.VideoUploadedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class EncodingService {
    private final S3Client s3Client;
    private final KafkaTemplate<String, VideoEncodedEvent> kafkaTemplate;

    @Value("${aws.s3.bucket-name}")
    private String bucketName;

    @Value("${spring.cloud.aws.region.static}")
    private String region;

    @Value("${ffmpeg.path}")
    private String ffmpegPath;

    @Value("${encoding.base-path}")
    private String basePath;

    private static final String VIDEO_ENCODED_TOPIC = "video.encoded";
    private static final List<int[]> VIDEO_QUALITIES = Arrays.asList(
            new int[]{1920, 5000, 1080}, // 1080p - 5000k bitrate
            new int[]{1280, 2800, 720},  // 720p - 2800k bitrate
            new int[]{854, 1200, 480},   // 480p - 1200k bitrate
            new int[]{640, 800, 360}     // 360p - 800k bitrate
    );

    public void encodeVideo(VideoUploadedEvent event) {
        log.info("Encoding video event: {}", event.getMovieId());

        String jobPath = String.format("%s/%s", basePath, event.getMovieId());

        try {
            Files.createDirectories(Paths.get(jobPath));
            Files.createDirectories(Paths.get(jobPath + "/encoded"));

            String localVideoPath = String.format("%s/raw_video.mp4", jobPath);
            downloadFromS3(event.getVideoKey(), localVideoPath);
            log.info("Raw video downloaded: {}", localVideoPath);

            for (int[] quality : VIDEO_QUALITIES) {
                int width = quality[0];
                int bitrate = quality[1];
                int height = quality[2];
                String qualityDir = String.format("%s/encoded/%sp", jobPath, height);
                Files.createDirectories(Paths.get(qualityDir));
                encodeToHLS(localVideoPath, qualityDir, width, height, bitrate);
                log.info("Encoded {}p Successfully", height);
            }
            String masterPlaylistPath = String.format("%s/encoded/master.m3u8", jobPath);
            generateMasterPlaylist(masterPlaylistPath);
            log.info("Master playlist generated");
            String encodedPrefix = String.format("encoded/%s", event.getMovieId());
            uploadEncodedFileToS3(String.format("%s/encoded", jobPath), encodedPrefix);
            log.info("All encoded files uploaded to S3");
            String masterPlaylistKey = String.format("%s/master.m3u8", encodedPrefix);
            // Region-qualified endpoint. The region-less form resolves only for
            // us-east-1 and otherwise relies on a redirect, which not every client
            // follows. content-service persists this as the movie's hls_url, so it
            // has to address the object correctly. It is not a playable URL on its
            // own: the bucket is private, and playback goes through
            // streaming-services, which signs each request.
            String hlsUrl = String.format(
                    "https://%s.s3.%s.amazonaws.com/%s", bucketName, region, masterPlaylistKey);
            VideoEncodedEvent encodedEvent = VideoEncodedEvent.builder()
                    .movieId(event.getMovieId())
                    .hlsUrl(hlsUrl)
                    .masterPlaylistKey(masterPlaylistKey)
                    .success(true)
                    .errorMessage(null)
                    .build();
            kafkaTemplate.send(VIDEO_ENCODED_TOPIC, event.getMovieId().toString(), encodedEvent);
            log.info("VideoEncodedEvent published for movie: {}", event.getMovieId());
        } catch (Exception e) {
            log.error("Error encoding video: {}", event.getMovieId(), e);
            VideoEncodedEvent failureEvent = VideoEncodedEvent.builder()
                    .movieId(event.getMovieId())
                    .hlsUrl(null)
                    .masterPlaylistKey(null)
                    .success(false)
                    .errorMessage(e.getMessage())
                    .build();
            kafkaTemplate.send(VIDEO_ENCODED_TOPIC, event.getMovieId().toString(), failureEvent);
            log.info("Failed VideoEncodedEvent published for movie: {}", event.getMovieId());
        } finally {
            cleanTempFile(jobPath);
        }
    }

    private void downloadFromS3(String s3Key, String localVideoPath) {
        GetObjectRequest getObjectRequest = GetObjectRequest.builder().bucket(bucketName).key(s3Key).build();
        s3Client.getObject(getObjectRequest, Paths.get(localVideoPath));
    }

    private void encodeToHLS(String inputPath, String outputDir, int width, int height, int bitrate) throws IOException, InterruptedException {
        String playlistPath = outputDir + "/playlist.m3u8";
        String segmentPattern = outputDir + "/segment_%03d.ts";

        List<String> command = Arrays.asList(
                ffmpegPath,
                "-i", inputPath,
                "-vf", "scale=" + width + ":" + height,
                "-c:v", "libx264",
                "-b:v", bitrate + "k",
                "-c:a", "aac",
                "-b:a", "128k",
                "-hls_time", "10",
                "-hls_list_size", "0",
                "-hls_segment_filename", segmentPattern,
                "-f", "hls", playlistPath
        );

        ProcessBuilder processBuilder = new ProcessBuilder(command);
        processBuilder.redirectErrorStream(true);
        Process process = processBuilder.start();
        int exitCode = process.waitFor();
        if (exitCode != 0) {
            throw new RuntimeException(String.format("FFMPEG encoding failed with exit code %d", exitCode));
        }
    }

    private void generateMasterPlaylist(String masterPlaylistPath) throws IOException {
        StringBuilder master = new StringBuilder();
        master.append("#EXTM3U\n");
        master.append("#EXT-X-VERSION:3\n\n");
        int[][] quality = {
                {1920, 5000, 1080},
                {1280, 2800, 720},
                {854, 1200, 480},
                {640, 800, 360}
        };
        for (int[] q : quality) {
            int width = q[0];
            int bitrate = q[1];
            int height = q[2];

            master.append("#EXT-X-STREAM-INF:BANDWIDTH=")
                    .append(bitrate * 1000)
                    .append(", RESOLUTION=").append(width).append("x").append(height)
                    .append(",CODECS=\"avc1.42e01e,mp4a.40.2\"\n");
            master.append(height).append("p/playlist.m3u8\n\n");
        }
        Files.writeString(Paths.get(masterPlaylistPath), master.toString());
    }

    private void uploadEncodedFileToS3(String localDir, String s3Prefix) {
        // Resolve to an absolute, normalized path up front: the keys are derived by
        // relativizing each file against this root, and mixing a relative root with
        // absolute file paths is what previously leaked the local directory tree
        // (".../g-service/tmp/encoding/...") into the S3 keys.
        Path baseDir = Paths.get(localDir).toAbsolutePath().normalize();
        uploadLocalDirectoryToS3(baseDir.toFile(), baseDir, s3Prefix);
    }

    private void uploadLocalDirectoryToS3(File dir, Path baseDir, String s3Prefix) {
        File[] files = dir.listFiles();
        if (files == null) {
            log.warn("Could not list directory {}, skipping upload", dir);
            return;
        }
        for (File file : files) {
            if (file.isDirectory()) {
                uploadLocalDirectoryToS3(file, baseDir, s3Prefix);
            } else {
                Path absoluteFile = file.toPath().toAbsolutePath().normalize();
                String relativePath = baseDir.relativize(absoluteFile)
                        .toString()
                        .replace(File.separatorChar, '/');
                String s3Key = s3Prefix + "/" + relativePath;
                String contentType = file.getName().endsWith(".m3u8") ? "application/x-mpegURL" : "video/MP2T";
                PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                        .bucket(bucketName)
                        .key(s3Key)
                        .contentType(contentType)
                        .build();
                s3Client.putObject(putObjectRequest, RequestBody.fromFile(file));
                log.info("Uploaded {} to S3", s3Key);
            }
        }
    }

    private void cleanTempFile(String jobPath) {
        try {
            Path dirPath = Paths.get(jobPath);
            if (Files.exists(dirPath)) {
                Files.walk(dirPath)
                        .sorted(java.util.Comparator.reverseOrder())
                        .map(Path::toFile)
                        .forEach(File::delete);
                log.info("Deleted temp file {}", jobPath);
            }
        } catch (IOException e) {
            log.warn("Error deleting temp file {}", e.getMessage());
        }
    }
}
