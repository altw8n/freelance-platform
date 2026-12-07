import { jsonBody, request, writeRequest } from '../../api'

export type PublicReview = { id: number; rating: number; comment: string; createdAt: string }
export type OrderReview = { review: PublicReview; visible: boolean }
export type ProfileReviews = { average: number | null; count: number; items: PublicReview[]; nextBefore: number | null }

export async function publishReview(taskId: string, rating: number, comment: string): Promise<void> {
  await writeRequest(`/api/tasks/${taskId}/review`, { method: 'POST', ...jsonBody({ rating, comment }) })
}

export async function getProfileReviews(id: string, signal: AbortSignal, before?: number): Promise<ProfileReviews> {
  const response = await request(`/api/freelancer-profiles/${id}/reviews${before ? `?before=${before}` : ''}`, { signal })
  return response.json() as Promise<ProfileReviews>
}
