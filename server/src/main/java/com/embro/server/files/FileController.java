package com.embro.server.files;

import com.embro.engine.dst.DstFormatException;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

/** {@code /api/files}: the server endpoints of spec section Tech. */
@RestController
public class FileController {

    /** Body of the re-check call. */
    public record CheckRequest(Long profileId, String fabric) {
    }

    /** Body of the production-sheet call. */
    public record SheetRequest(String version, String traderId) {
    }

    /** Body of the colours call. */
    public record ColorsRequest(List<StopColor> colors, List<Integer> sequinStops) {
    }

    private final FileService service;

    public FileController(FileService service) {
        this.service = service;
    }

    /** Upload a DST: read, check, save. 400 with a plain message when it isn't a DST. */
    @PostMapping(value = "/api/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    FileView upload(@RequestParam("file") MultipartFile file,
                    @RequestParam(value = "profileId", required = false) Long profileId,
                    @RequestParam(value = "fabric", required = false) String fabric)
            throws IOException, DstFormatException {
        return service.upload(file.getBytes(), file.getOriginalFilename(), profileId, fabric);
    }

    @GetMapping("/api/files")
    List<FileRecord.ListItem> list() {
        return service.list();
    }

    @GetMapping("/api/files/{id}")
    FileView open(@PathVariable("id") UUID id) throws DstFormatException {
        return service.open(id);
    }

    @GetMapping(value = "/api/files/{id}/stitches", produces = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    byte[] stitches(@PathVariable("id") UUID id) throws DstFormatException {
        return service.stitches(id);
    }

    @PostMapping("/api/files/{id}/check")
    FileView recheck(@PathVariable("id") UUID id, @RequestBody CheckRequest body) throws DstFormatException {
        return service.recheck(id, body.profileId(), body.fabric());
    }

    /** Production sheet PDF, downloaded as a file; every export is logged. */
    @PostMapping("/api/files/{id}/sheet")
    ResponseEntity<byte[]> sheet(@PathVariable("id") UUID id, @RequestBody SheetRequest body) throws DstFormatException {
        FileService.Sheet sheet = service.sheet(id, body.version(), body.traderId());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(sheet.fileName()).build().toString())
                .body(sheet.pdf());
    }

    @GetMapping("/api/files/{id}/exports")
    List<FileStore.Export> exports(@PathVariable("id") UUID id) {
        return service.exports(id);
    }

    @PutMapping("/api/files/{id}/colors")
    FileView colors(@PathVariable("id") UUID id, @RequestBody ColorsRequest body) throws DstFormatException {
        return service.setColors(id, body.colors(), body.sequinStops());
    }
}
