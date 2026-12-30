import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, switchMap } from 'rxjs';
import { MediaAsset, UploadInitResponse } from './api.models';

@Injectable({ providedIn: 'root' })
export class MediaService {
  private readonly http = inject(HttpClient);

  initUpload(file: File): Observable<UploadInitResponse> {
    return this.http.post<UploadInitResponse>('/api/v1/media/uploads', {
      contentType: file.type || 'application/octet-stream',
      sizeBytes: file.size,
    });
  }

  uploadToStorage(init: UploadInitResponse, file: File): Observable<void> {
    const headers = new HttpHeaders(init.headers ?? {});
    return this.http.put<void>(init.uploadUrl, file, { headers });
  }

  completeUpload(uploadId: string): Observable<MediaAsset> {
    return this.http.post<MediaAsset>(
      `/api/v1/media/uploads/${encodeURIComponent(uploadId)}/complete`,
      {},
    );
  }

  uploadImage(file: File): Observable<MediaAsset> {
    return this.initUpload(file).pipe(
      switchMap((init) =>
        this.uploadToStorage(init, file).pipe(switchMap(() => this.completeUpload(init.uploadId))),
      ),
    );
  }

  getMedia(mediaId: string): Observable<MediaAsset> {
    return this.http.get<MediaAsset>(`/api/v1/media/${encodeURIComponent(mediaId)}`);
  }
}
