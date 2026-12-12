import axios from 'axios';
import { httpClient, resolveApiAssetUrl } from './httpClient';
import { Attachment, PresignUploadResponse } from '../types';

export const MAX_UPLOAD_SIZE_BYTES = 100 * 1024 * 1024;

export const mediaApi = {
  async uploadFile(
    file: File | Blob,
    fileName: string,
    onProgress?: (percent: number) => void,
    durationSeconds?: number
  ): Promise<Attachment> {
    if (file.size > MAX_UPLOAD_SIZE_BYTES) {
      throw new Error('File exceeds the 25 MB upload limit');
    }

    const contentType = file.type || 'application/octet-stream';
    const presignRes = await httpClient.post<PresignUploadResponse>('/media/presign', {
      fileName,
      contentType,
      sizeBytes: file.size,
    });

    const presign = presignRes.data;
    if (presign.provider === 'cloudinary') {
      const formData = new FormData();
      Object.entries(presign.formFields).forEach(([k, v]) => formData.append(k, v));
      formData.append('file', file, fileName);
      const cloudRes = await axios.post<{ secure_url: string; bytes: number }>(
        presign.uploadUrl,
        formData,
        {
          onUploadProgress: (evt) => {
            if (evt.total && onProgress) {
              onProgress(Math.round((evt.loaded * 100) / evt.total));
            }
          },
        }
      );
      return {
        url: cloudRes.data.secure_url,
        fileName,
        mimeType: contentType,
        sizeBytes: cloudRes.data.bytes ?? file.size,
        durationSeconds: durationSeconds ?? null,
      };
    }

    const rawUploadUrl = resolveApiAssetUrl(presign.uploadUrl);
    const uploadUrl = durationSeconds !== undefined
      ? `${rawUploadUrl}&duration=${durationSeconds}`
      : rawUploadUrl;

    const arrayBuffer = await file.arrayBuffer();
    const uploadRes = await axios.put<Attachment>(uploadUrl, arrayBuffer, {
      headers: {
        'Content-Type': 'application/octet-stream',
      },
      onUploadProgress: (evt) => {
        if (evt.total && onProgress) {
          onProgress(Math.round((evt.loaded * 100) / evt.total));
        }
      },
    });
    return uploadRes.data;
  },
};
