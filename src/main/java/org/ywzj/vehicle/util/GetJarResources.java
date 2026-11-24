package org.ywzj.vehicle.util;

import net.neoforged.fml.ModList;
import net.neoforged.fml.jarcontents.JarContents;
import org.ywzj.vehicle.YwzjVehicle;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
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
        try (InputStream stream = readModFile(srcPath)) {
            if (stream == null) {
                throw new NoSuchFileException(srcPath);
            }
            Path target = root.resolve(path);
            Files.createDirectories(target.toAbsolutePath().getParent());
            Files.copy(stream, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to copy mod resource: " + srcPath, e);
        }
    }

    /**
     * 复制本模组的文件夹到指定文件夹，覆盖同名文件。
     *
     */
    public static void copyModDirectory(String sourcePath, Path targetPath) {
        copyDirectory(getModContents(), sourcePath, targetPath);
    }

    static void copyDirectory(JarContents contents, String sourcePath, Path targetPath) {
        String folder = sourcePath.replaceAll("^/+|/+$", "");
        String prefix = folder.isEmpty() ? "" : folder + "/";
        Path root = targetPath.toAbsolutePath().normalize();
        boolean[] copied = {false};
        // 新版加载器只提供文件资源，直接遍历模组内容以兼容开发目录和发布包。
        contents.visitContent(folder, (relativePath, resource) -> {
            if (!relativePath.startsWith(prefix)) {
                return;
            }
            Path target = root.resolve(relativePath.substring(prefix.length())).normalize();
            if (!target.startsWith(root)) {
                throw new IllegalArgumentException("Invalid mod resource path: " + relativePath);
            }
            try (InputStream stream = resource.open()) {
                Files.createDirectories(target.getParent());
                Files.copy(stream, target, StandardCopyOption.REPLACE_EXISTING);
                copied[0] = true;
            } catch (IOException e) {
                throw new UncheckedIOException("Failed to copy mod resource: " + relativePath, e);
            }
        });
        if (!copied[0]) {
            throw new IllegalStateException("Mod resource directory is missing or empty: " + sourcePath);
        }
    }

    @Nullable
    public static InputStream readModFile(String filePath) {
        try {
            return getModContents().openFile(filePath.replaceAll("^/+", ""));
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read mod resource: " + filePath, e);
        }
    }

    private static JarContents getModContents() {
        return ModList.get().getModFileById(YwzjVehicle.MOD_ID).getFile().getContents();
    }

    public static void copyFolder(URI sourceURI, Path targetPath) throws IOException {
        Path root = Paths.get(sourceURI);
        // 使用路径计算相对位置，避免中文和空格被 URI 转义后变成新文件名。
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                Files.createDirectories(targetPath.resolve(root.relativize(dir).toString()));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.copy(file, targetPath.resolve(root.relativize(file).toString()), StandardCopyOption.REPLACE_EXISTING);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    public static void deleteFiles(Path targetPath) throws IOException {
        Files.walkFileTree(targetPath, new SimpleFileVisitor<>() {
            // 先去遍历删除文件
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            // 再去遍历删除目录
            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                if (exc != null) {
                    throw exc;
                }
                Files.delete(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }

}
