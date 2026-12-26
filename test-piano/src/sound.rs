use std::{
    io::Cursor,
    num::NonZero,
    sync::{
        Arc,
        atomic::{AtomicBool, Ordering},
    },
    time::Duration,
};

use rodio::{Decoder, DeviceSinkBuilder, MixerDeviceSink, Source};

macro_rules! samples {
    ($($key:literal)*) => { [$(($key, include_bytes!(concat!("../../samples/piano/", $key, ".ogg")).as_slice())),*] };
}

const SAMPLES: [(u8, &[u8]); 30] = samples!(21 24 27 30 33 36 39 42 45 48 51 54 57 60 63 66 69 72 75 78 81 84 87 90 93 96 99 102 105 108);
const SAMPLE_RATE: u32 = 44_100;
const VOLUME: f32 = 0.45;
const RELEASE_PER_SAMPLE: f32 = 0.9996;

pub struct Sound {
    device: MixerDeviceSink,
    recordings: Vec<(u8, Arc<[f32]>)>,
}

impl Sound {
    pub fn open() -> Result<Self, Box<dyn std::error::Error>> {
        let recordings = SAMPLES
            .into_iter()
            .map(|(key, bytes)| Ok((key, Decoder::try_from(Cursor::new(bytes))?.collect())))
            .collect::<Result<_, rodio::decoder::DecoderError>>()?;
        Ok(Self { device: DeviceSinkBuilder::open_default_sink()?, recordings })
    }

    pub fn play(&self, key: u8) -> HeldNote {
        let (recorded, samples) = self.recordings.iter().min_by_key(|(recorded, _)| recorded.abs_diff(key)).unwrap();
        let held = Arc::new(AtomicBool::new(true));
        self.device.mixer().add(Voice {
            samples: samples.clone(),
            position: 0.0,
            speed: 2f64.powf((f64::from(key) - f64::from(*recorded)) / 12.0),
            volume: VOLUME,
            held: held.clone(),
        });
        HeldNote(held)
    }
}

pub struct HeldNote(Arc<AtomicBool>);

impl Drop for HeldNote {
    fn drop(&mut self) {
        self.0.store(false, Ordering::Relaxed);
    }
}

struct Voice {
    samples: Arc<[f32]>,
    position: f64,
    speed: f64,
    volume: f32,
    held: Arc<AtomicBool>,
}

impl Iterator for Voice {
    type Item = f32;

    fn next(&mut self) -> Option<f32> {
        let index = self.position as usize;
        let (a, b) = (*self.samples.get(index)?, *self.samples.get(index + 1)?);
        if !self.held.load(Ordering::Relaxed) {
            self.volume *= RELEASE_PER_SAMPLE;
            if self.volume < 0.0005 {
                return None;
            }
        }
        let value = a + (b - a) * self.position.fract() as f32;
        self.position += self.speed;
        Some(value * self.volume)
    }
}

impl Source for Voice {
    fn current_span_len(&self) -> Option<usize> {
        None
    }

    fn channels(&self) -> NonZero<u16> {
        NonZero::<u16>::MIN
    }

    fn sample_rate(&self) -> NonZero<u32> {
        const { NonZero::new(SAMPLE_RATE).unwrap() }
    }

    fn total_duration(&self) -> Option<Duration> {
        None
    }
}
