import { Dictionary } from '../../core/i18n/fr';
import { Lang } from '../../core/i18n/i18n';

export type OppType = 'logo' | 'social' | 'web' | 'photo' | 'print' | 'video';
export type OppMode = 'remote' | 'onsite' | 'hybrid';

export interface SampleOpportunity {
  id: number;
  company: string;
  city: string;
  type: OppType;
  mode: OppMode;
  /** One amount, or a range, in TND. */
  budget: [number] | [number, number];
  /** Days from today, so the example dates never look stale. */
  deadlineInDays: number;
  title: Record<Lang, string>;
}

export const TYPE_LABEL: Record<OppType, keyof Dictionary> = {
  logo: 'type_logo', social: 'type_social', web: 'type_web', photo: 'type_photo', print: 'type_print', video: 'type_video',
};
export const MODE_LABEL: Record<OppMode, keyof Dictionary> = {
  remote: 'mode_remote', onsite: 'mode_onsite', hybrid: 'mode_hybrid',
};

/**
 * Illustrative examples for the public landing page only. The real opportunities arrive with the
 * marketplace service (Sprint 3); the page says clearly that these are examples.
 */
export const SAMPLE_OPPORTUNITIES: SampleOpportunity[] = [
  { id: 1, company: 'Café El Medina', city: 'Tunis', type: 'social', mode: 'remote', budget: [400], deadlineInDays: 9,
    title: { fr: 'Réseaux sociaux pour un café', en: 'Social media for a café', ar: 'إدارة صفحات التواصل لمقهى' } },
  { id: 2, company: 'Pâtisserie Dar Sousse', city: 'Sousse', type: 'logo', mode: 'onsite', budget: [300, 500], deadlineInDays: 14,
    title: { fr: 'Logo pour une pâtisserie', en: 'Logo for a pâtisserie', ar: 'شعار لمحل حلويات' } },
  { id: 3, company: 'Boutique Nour', city: 'Sousse', type: 'web', mode: 'hybrid', budget: [1200, 1800], deadlineInDays: 21,
    title: { fr: 'Site web pour une boutique', en: 'Website for a boutique', ar: 'موقع إلكتروني لمتجر' } },
  { id: 4, company: 'Studio Carthage', city: 'Tunis', type: 'video', mode: 'hybrid', budget: [600, 900], deadlineInDays: 12,
    title: { fr: 'Vidéo de présentation', en: 'Presentation video', ar: 'فيديو تعريفي' } },
  { id: 5, company: 'Maison Sfax', city: 'Sfax', type: 'photo', mode: 'onsite', budget: [250, 400], deadlineInDays: 7,
    title: { fr: 'Photos de produits', en: 'Product photos', ar: 'صور منتجات' } },
  { id: 6, company: 'Hôtel Les Dunes', city: 'Monastir', type: 'print', mode: 'onsite', budget: [200, 350], deadlineInDays: 18,
    title: { fr: 'Menu imprimé', en: 'Printed menu', ar: 'قائمة طعام مطبوعة' } },
  { id: 7, company: 'Clinique Salma', city: 'Tunis', type: 'web', mode: 'remote', budget: [900, 1500], deadlineInDays: 25,
    title: { fr: 'Site de prise de rendez-vous', en: 'Appointment website', ar: 'موقع لحجز المواعيد' } },
  { id: 8, company: 'Épicerie Zitouna', city: 'Nabeul', type: 'logo', mode: 'remote', budget: [250, 400], deadlineInDays: 10,
    title: { fr: "Identité visuelle d'épicerie", en: 'Grocery brand identity', ar: 'هوية بصرية لمتجر مواد غذائية' } },
  { id: 9, company: 'Atlas Fitness', city: 'Bizerte', type: 'social', mode: 'hybrid', budget: [350, 600], deadlineInDays: 16,
    title: { fr: 'Contenu Instagram pour une salle de sport', en: 'Instagram content for a gym', ar: 'محتوى إنستغرام لقاعة رياضة' } },
  { id: 10, company: 'Librairie Ibn Rochd', city: 'Nabeul', type: 'print', mode: 'onsite', budget: [180, 300], deadlineInDays: 20,
    title: { fr: 'Affiches et flyers', en: 'Posters and flyers', ar: 'ملصقات ومطويات' } },
  { id: 11, company: 'Agence Jasmin', city: 'Sfax', type: 'video', mode: 'remote', budget: [500, 800], deadlineInDays: 13,
    title: { fr: 'Montage de vidéos courtes', en: 'Short video editing', ar: 'مونتاج فيديوهات قصيرة' } },
  { id: 12, company: 'Restaurant El Ward', city: 'Tunis', type: 'photo', mode: 'onsite', budget: [300, 450], deadlineInDays: 8,
    title: { fr: 'Photos des plats', en: 'Dish photography', ar: 'تصوير الأطباق' } },
];
