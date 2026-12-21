import { CinemaCameraGear, CinemaLensGear, CinemaLensPreset } from "../types/studio";

export const CINEMA_LENS_PRESETS: CinemaLensPreset[] = [
  { mm: "14", label: "14mm", description: "Ultra-wide — vast landscapes, tight interiors", fovDegrees: 114 },
  { mm: "24", label: "24mm", description: "Wide — establishing shots with subject", fovDegrees: 84 },
  { mm: "35", label: "35mm", description: "Director's lens — natural, most scenes", fovDegrees: 63 },
  { mm: "50", label: "50mm", description: "Standard — sees like the human eye", fovDegrees: 46 },
  { mm: "85", label: "85mm", description: "Portrait — close-ups, soft bokeh", fovDegrees: 28 },
  { mm: "135", label: "135mm", description: "Telephoto — distant, compressed look", fovDegrees: 18 },
];

export function closestCinemaLensPreset(selectedMm: number): CinemaLensPreset {
  const exact = CINEMA_LENS_PRESETS.find((l) => Number(l.mm) === selectedMm);
  if (exact) return exact;
  return CINEMA_LENS_PRESETS.reduce((best, curr) => {
    return Math.abs(Number(curr.mm) - selectedMm) < Math.abs(Number(best.mm) - selectedMm)
      ? curr
      : best;
  }, CINEMA_LENS_PRESETS[2]);
}

export const CINEMA_LENSES: CinemaLensGear[] = [
  {
    id: "arri_signature_prime",
    brand: "ARRI",
    model: "Signature Prime",
    photographedLabel: "15mm T1.8",
    primaryFocalMm: 35,
    availableFocalLengthsMm: [12, 15, 18, 21, 25, 29, 35, 40, 47, 58, 75, 95, 125, 150, 200, 280],
    tStopLabel: "T1.8–T2.8",
    formatLabel: "Large Format · LPL",
    photoUrl: "/assets/gear/lens_arri_signature_prime.webp",
    sourceAttribution: "Official ARRI product photo",
  },
  {
    id: "zeiss_supreme_prime",
    brand: "ZEISS",
    model: "Supreme Prime",
    photographedLabel: "85mm T1.5",
    primaryFocalMm: 85,
    availableFocalLengthsMm: [15, 18, 21, 25, 29, 35, 40, 50, 65, 85, 100, 135, 150, 200],
    tStopLabel: "T1.5–T2.2",
    formatLabel: "Full Frame · PL",
    photoUrl: "/assets/gear/lens_zeiss_supreme_prime.webp",
    sourceAttribution: "AbelCine product photo",
  },
  {
    id: "zeiss_cp3",
    brand: "ZEISS",
    model: "CP.3",
    photographedLabel: "18mm T2.9",
    primaryFocalMm: 18,
    availableFocalLengthsMm: [15, 18, 21, 25, 28, 35, 50, 85, 100, 135],
    tStopLabel: "T2.1–T2.9",
    formatLabel: "Full Frame · PL",
    photoUrl: "/assets/gear/lens_zeiss_cp3.webp",
    sourceAttribution: "AbelCine product photo",
  },
  {
    id: "cooke_s4i",
    brand: "Cooke",
    model: "S4/i",
    photographedLabel: "100mm T2.0",
    primaryFocalMm: 100,
    availableFocalLengthsMm: [12, 14, 16, 18, 21, 25, 27, 32, 35, 40, 50, 65, 75, 100, 135, 150, 180, 300],
    tStopLabel: "T2.0",
    formatLabel: "Super 35 · PL",
    photoUrl: "/assets/gear/lens_cooke_s4.webp",
    sourceAttribution: "Official Cooke Optics photo",
  },
  {
    id: "cooke_s7i",
    brand: "Cooke",
    model: "S7/i",
    photographedLabel: "27mm T2.0",
    primaryFocalMm: 50,
    availableFocalLengthsMm: [16, 18, 21, 25, 27, 32, 40, 50, 65, 75, 100, 135, 180, 300],
    tStopLabel: "T2.0",
    formatLabel: "Full Frame Plus · PL",
    photoUrl: "/assets/gear/lens_cooke_s7.webp",
    sourceAttribution: "CVP product photo",
  },
  {
    id: "canon_cne",
    brand: "Canon",
    model: "CN-E",
    photographedLabel: "50mm T1.3 L F",
    primaryFocalMm: 50,
    availableFocalLengthsMm: [14, 20, 24, 35, 50, 85, 135],
    tStopLabel: "T1.3–T3.1",
    formatLabel: "Full Frame · EF",
    photoUrl: "/assets/gear/lens_canon_cne.webp",
    sourceAttribution: "Official Canon product photo",
  },
  {
    id: "canon_sumire_prime",
    brand: "Canon",
    model: "Sumire Prime",
    photographedLabel: "50mm T1.3 FP X",
    primaryFocalMm: 50,
    availableFocalLengthsMm: [14, 20, 24, 35, 50, 85, 135],
    tStopLabel: "T1.3–T3.1",
    formatLabel: "Full Frame · PL",
    photoUrl: "/assets/gear/lens_canon_sumire.webp",
    sourceAttribution: "Official Canon product photo",
  },
  {
    id: "sony_cinealta",
    brand: "Sony",
    model: "CineAlta",
    photographedLabel: "SCL-PK6 Set",
    primaryFocalMm: 35,
    availableFocalLengthsMm: [20, 25, 35, 50, 85, 135],
    tStopLabel: "T2.0",
    formatLabel: "Super 35 · PL",
    photoUrl: "/assets/gear/lens_sony_cinealta.webp",
    sourceAttribution: "SPECTRAtech authorized Sony photo",
  },
  {
    id: "angenieux_optimo",
    brand: "Angénieux",
    model: "Optimo Prime",
    photographedLabel: "18mm + Full Set",
    primaryFocalMm: 18,
    availableFocalLengthsMm: [18, 21, 24, 28, 32, 40, 50, 60, 75, 100, 135, 200],
    tStopLabel: "T1.8–T2.2",
    formatLabel: "Full Frame · LPL / PL",
    photoUrl: "/assets/gear/lens_angenieux_optimo.webp",
    sourceAttribution: "AbelCine product photo",
  },
  {
    id: "leica_summilux_c",
    brand: "Leica",
    model: "Summilux-C",
    photographedLabel: "21–50mm T1.4 Set",
    primaryFocalMm: 35,
    availableFocalLengthsMm: [16, 18, 21, 25, 29, 35, 40, 50, 65, 75, 100, 135],
    tStopLabel: "T1.4",
    formatLabel: "Super 35 · PL",
    photoUrl: "/assets/gear/lens_leica_summilux_c.webp",
    sourceAttribution: "ServiceVision rental photo",
  },
  {
    id: "atlas_orion_anamorphic",
    brand: "Atlas",
    model: "Orion Anamorphic",
    photographedLabel: "18mm T2.0",
    primaryFocalMm: 18,
    availableFocalLengthsMm: [18, 21, 25, 28, 32, 40, 50, 65, 80, 100, 135, 200],
    tStopLabel: "T2.0 (200mm T3.2)",
    formatLabel: "2x Anamorphic · PL",
    photoUrl: "/assets/gear/lens_atlas_orion.webp",
    sourceAttribution: "Official Atlas Lens Co. photo",
  },
  {
    id: "red_pro_prime",
    brand: "RED",
    model: "Pro Prime",
    photographedLabel: "Prime Set",
    primaryFocalMm: 35,
    availableFocalLengthsMm: [18, 25, 35, 50, 85, 100, 300],
    tStopLabel: "T1.8 (300mm T2.9)",
    formatLabel: "Super 35 · PL",
    photoUrl: "/assets/gear/lens_red_pro_prime.webp",
    sourceAttribution: "HDGear archive photo",
  },
];

export const CINEMA_CAMERAS: CinemaCameraGear[] = [
  {
    id: "arri_alexa_35",
    brand: "ARRI",
    model: "Alexa 35",
    sensorSummary: "Super 35 · 4.6K · 27.99 × 19.22 mm",
    photoUrl: "/assets/gear/cam_arri_alexa_35.webp",
    sourceAttribution: "AbelCine product photo",
  },
  {
    id: "arri_alexa_mini_lf",
    brand: "ARRI",
    model: "Alexa Mini LF",
    sensorSummary: "Large Format · 4.5K · 36.70 × 25.54 mm",
    photoUrl: "/assets/gear/cam_arri_alexa_mini_lf.webp",
    sourceAttribution: "Wikimedia Commons",
  },
  {
    id: "arri_alexa_65",
    brand: "ARRI",
    model: "Alexa 65",
    sensorSummary: "65mm Large Format · 54.12 × 25.58 mm",
    photoUrl: "/assets/gear/cam_arri_alexa_65.webp",
    sourceAttribution: "Official ARRI Rental photo",
  },
  {
    id: "red_v_raptor",
    brand: "RED",
    model: "V-Raptor",
    sensorSummary: "VistaVision 8K VV · 40.96 × 21.60 mm",
    photoUrl: "/assets/gear/cam_red_v_raptor.webp",
    sourceAttribution: "Official RED docs photo",
  },
  {
    id: "red_v_raptor_xl",
    brand: "RED",
    model: "V-Raptor XL",
    sensorSummary: "Super 35 · 8K S35 · 26.21 × 13.82 mm",
    photoUrl: "/assets/gear/cam_red_v_raptor_xl.webp",
    sourceAttribution: "Wikimedia Commons",
  },
  {
    id: "sony_venice_2",
    brand: "Sony",
    model: "VENICE 2",
    sensorSummary: "Full-Frame · 8.6K · 35.9 × 24.0 mm",
    photoUrl: "/assets/gear/cam_sony_venice_2.webp",
    sourceAttribution: "AbelCine product photo",
  },
  {
    id: "sony_fx9",
    brand: "Sony",
    model: "FX9",
    sensorSummary: "Full-Frame · 6K · 35.7 × 18.8 mm",
    photoUrl: "/assets/gear/cam_sony_fx9.webp",
    sourceAttribution: "Wikimedia Commons",
    darkPhotoBackdrop: true,
  },
  {
    id: "bmd_ursa_cine_12k",
    brand: "Blackmagic",
    model: "URSA Cine 12K",
    sensorSummary: "Large Format · 12K · 36.0 × 24.0 mm",
    photoUrl: "/assets/gear/cam_bmd_ursa_cine_12k.webp",
    sourceAttribution: "Official Blackmagic Design photo",
  },
  {
    id: "bmd_ursa_mini_pro_12k",
    brand: "Blackmagic",
    model: "URSA Mini Pro 12K",
    sensorSummary: "Super 35 · 12K · 27.03 × 14.25 mm",
    photoUrl: "/assets/gear/cam_bmd_ursa_mini_pro_12k.webp",
    sourceAttribution: "Official Blackmagic Design photo",
  },
  {
    id: "panavision_millennium_dxl2",
    brand: "Panavision",
    model: "Millennium DXL2",
    sensorSummary: "Large Format · 8K VV · 40.96 × 21.60 mm",
    photoUrl: "/assets/gear/cam_panavision_dxl2.webp",
    sourceAttribution: "Official Panavision product photo",
  },
  {
    id: "imax_framing",
    brand: "IMAX",
    model: "Cinema Framing",
    sensorSummary: "Emulated monumental cinema framing (prompt instruction only)",
    photoUrl: null,
    sourceAttribution: "Prompt-emulated framing preset",
  },
];

export function findCinemaLens(id: string | null | undefined): CinemaLensGear | undefined {
  if (!id) return undefined;
  return CINEMA_LENSES.find((l) => l.id === id);
}

export function findCinemaCamera(id: string | null | undefined): CinemaCameraGear | undefined {
  if (!id) return undefined;
  return CINEMA_CAMERAS.find((c) => c.id === id);
}
