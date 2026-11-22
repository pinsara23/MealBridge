package org.se.mealbridge.util;

import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

@Component
public class FileStorageutil {

    private final Path uploadPath = Paths.get("uploads");

    public FileStorageutil() {
        try{
            Files.createDirectories(uploadPath);
        } catch (IOException e) {
            throw new RuntimeException(e.getMessage());
        }
    }

    /** Resolves a stored file name inside the upload directory; refuses anything that escapes it. */
    public Path resolve(String fileName) {
        Path root = uploadPath.toAbsolutePath().normalize();
        Path resolved = root.resolve(fileName).normalize();
        if (!resolved.startsWith(root)) {
            throw new IllegalArgumentException("Invalid file name");
        }
        return resolved;
    }

    public String saveFile(MultipartFile file){
        try{
            //random name for file name
            // strip any directory part ("../../x") a client may put in the file name
            String original = file.getOriginalFilename() == null ? "file" : Paths.get(file.getOriginalFilename()).getFileName().toString();
            String fileName = UUID.randomUUID().toString()+"_"+original;

            //save to  disk
            Path targetLocation = this.uploadPath.resolve(fileName);
            Files.copy(file.getInputStream(),targetLocation, StandardCopyOption.REPLACE_EXISTING);

            return fileName;

        } catch (IOException e) {
            throw new RuntimeException(e.getMessage());
        }
    }
}
