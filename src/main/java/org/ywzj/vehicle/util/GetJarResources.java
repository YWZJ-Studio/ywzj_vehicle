package org.ywzj.vehicle.util;

import org.apache.commons.io.FileUtils;
import org.ywzj.vehicle.YwzjVehicle;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;

/**
 * 参考自TaCZ
 */
public final class GetJarResources {

    private GetJarResources() {}

    /**
     * 复制本模组的文件到指定文件夹。将强行覆盖原文件。
     *
     * @param srcPath jar 中的源文件地址
     * @param root    想要复制到的根目录
     * @param path    复制后的路径
     */
    public static void copyModFile(String srcPath, Path root, String path) {
        URL url = YwzjVehicle.class.getResource(srcPath);
        try {
            if (url != null) {
                FileUtils.copyURLToFile(url, root.resolve(path).toFile());
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    /**
     * 复制本模组的文件夹到指定文件夹。将强行覆盖原文件夹。
     *
     */
    public static void copyModDirectory(String sourcePath, Path targetPath) {
        URL url = YwzjVehicle.class.getResource(sourcePath);
        try {
            if (url != null) {
                copyFolder(url.toURI(), targetPath);
            }
        } catch (IOException e) {
            e.printStackTrace();
        } catch (URISyntaxException e) {
            throw new RuntimeException(e);
        }
    }

    @Nullable
    public static InputStream readModFile(String filePath) {
        URL url = YwzjVehicle.class.getResource(filePath);
        try {
            if (url != null) {
                return url.openStream();
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
        return null;
    }

    public static void copyFolder(URI sourceURI, Path targetPath) throws IOException {
        if (Files.isDirectory(targetPath)) {
            deleteFiles(targetPath);
        }
        copyFolder(Paths.get(sourceURI), targetPath);
    }

    public static void copyFolder(Path root, Path targetPath) throws IOException {
        Files.walkFileTree(root, new SimpleFileVisitor<>() {

            private Path target(Path source) throws IOException {
                Path path = targetPath.resolve(root.relativize(source).toString()).normalize();
                if (!path.startsWith(targetPath)) {
                    throw new IOException("Invalid resource path: " + source);
                }
                return path;
            }

            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                Files.createDirectories(target(dir));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                if (!attrs.isRegularFile()) {
                    throw new IOException("Invalid resource file: " + file);
                }
                Files.copy(file, target(file), StandardCopyOption.REPLACE_EXISTING);
                return FileVisitResult.CONTINUE;
            }

        });
    }

    public static void deleteFiles(Path targetPath) throws IOException {
        Files.walkFileTree(targetPath, new SimpleFileVisitor<>() {

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                Files.delete(dir);
                return FileVisitResult.CONTINUE;
            }

        });
    }

}
