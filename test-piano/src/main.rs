#![windows_subsystem = "windows"]

mod sound;

use std::collections::{BTreeMap, BTreeSet};

use eframe::egui::{self, Align2, Color32, FontId, Key, Pos2, Rect, Stroke, StrokeKind, Vec2};
use sound::{HeldNote, Sound};

const LOWEST: u8 = 21;
const HIGHEST: u8 = 108;
const WHITE_KEYS: f32 = 52.0;
const PRESSED: Color32 = Color32::from_rgb(79, 163, 255);
const TYPING_KEYS: [(Key, u8); 29] = [
    (Key::Z, 0),
    (Key::S, 1),
    (Key::X, 2),
    (Key::D, 3),
    (Key::C, 4),
    (Key::V, 5),
    (Key::G, 6),
    (Key::B, 7),
    (Key::H, 8),
    (Key::N, 9),
    (Key::J, 10),
    (Key::M, 11),
    (Key::Q, 12),
    (Key::Num2, 13),
    (Key::W, 14),
    (Key::Num3, 15),
    (Key::E, 16),
    (Key::R, 17),
    (Key::Num5, 18),
    (Key::T, 19),
    (Key::Num6, 20),
    (Key::Y, 21),
    (Key::Num7, 22),
    (Key::U, 23),
    (Key::I, 24),
    (Key::Num9, 25),
    (Key::O, 26),
    (Key::Num0, 27),
    (Key::P, 28),
];

struct TestPiano {
    sound: Result<Sound, String>,
    held: BTreeMap<u8, HeldNote>,
    lowest_typed: u8,
}

impl eframe::App for TestPiano {
    fn ui(&mut self, ui: &mut egui::Ui, _frame: &mut eframe::Frame) {
        let sound = match &self.sound {
            Ok(sound) => sound,
            Err(error) => {
                ui.heading(format!("No sound: {error}"));
                return;
            }
        };

        ui.label("Click keys, or type: Z row = lower octave, Q row = higher octave. Left / Right arrows move by an octave.");
        ui.input(|input| {
            if input.key_pressed(Key::ArrowLeft) {
                self.lowest_typed = (self.lowest_typed - 12).max(24);
            }
            if input.key_pressed(Key::ArrowRight) {
                self.lowest_typed = (self.lowest_typed + 12).min(72);
            }
        });

        let area = ui.available_rect_before_wrap();
        let keys = layout(area);
        let mut pressed: BTreeSet<u8> = ui.input(|input| {
            TYPING_KEYS.iter().filter(|(key, _)| input.key_down(*key)).map(|(_, offset)| self.lowest_typed + offset).collect()
        });
        if let Some(point) = ui.input(|input| input.pointer.interact_pos().filter(|_| input.pointer.primary_down())) {
            pressed.extend(keys.iter().rev().find(|(_, bounds)| bounds.contains(point)).map(|(key, _)| *key));
        }

        self.held.retain(|key, _| pressed.contains(key));
        for key in &pressed {
            self.held.entry(*key).or_insert_with(|| sound.play(*key));
        }
        self.draw(ui, &keys);
    }
}

impl TestPiano {
    fn draw(&self, ui: &egui::Ui, keys: &[(u8, Rect)]) {
        let painter = ui.painter();
        for (key, bounds) in keys {
            let (idle, text) = if is_black(*key) { (Color32::BLACK, Color32::WHITE) } else { (Color32::WHITE, Color32::BLACK) };
            let fill = if self.held.contains_key(key) { PRESSED } else { idle };
            painter.rect(*bounds, 3.0, fill, Stroke::new(1.0, Color32::DARK_GRAY), StrokeKind::Inside);

            let font = FontId::proportional(bounds.width() * 0.6);
            if key % 12 == 0 {
                painter.text(bounds.center_bottom(), Align2::CENTER_BOTTOM, format!("C{}", key / 12 - 1), font.clone(), text);
            }
            if let Some((typed, _)) = TYPING_KEYS.iter().find(|(_, offset)| self.lowest_typed + offset == *key) {
                let label = bounds.center_bottom() - Vec2::new(0.0, bounds.width());
                painter.text(label, Align2::CENTER_BOTTOM, typed.symbol_or_name(), font, text);
            }
        }
    }
}

fn is_black(key: u8) -> bool {
    matches!(key % 12, 1 | 3 | 6 | 8 | 10)
}

fn layout(area: Rect) -> Vec<(u8, Rect)> {
    let width = area.width() / WHITE_KEYS;
    let mut whites = 0.0;
    let mut keys: Vec<_> = (LOWEST..=HIGHEST)
        .map(|key| {
            let left = area.left() + whites * width;
            if is_black(key) {
                (key, Rect::from_min_size(Pos2::new(left - width * 0.3, area.top()), Vec2::new(width * 0.6, area.height() * 0.62)))
            } else {
                whites += 1.0;
                (key, Rect::from_min_size(Pos2::new(left, area.top()), Vec2::new(width, area.height())))
            }
        })
        .collect();
    keys.sort_by_key(|(key, _)| is_black(*key));
    keys
}

fn main() -> eframe::Result {
    let options = eframe::NativeOptions {
        viewport: egui::ViewportBuilder::default().with_inner_size([1400.0, 260.0]),
        ..Default::default()
    };
    eframe::run_native(
        "Test Piano",
        options,
        Box::new(|_| {
            Ok(Box::new(TestPiano {
                sound: Sound::open().map_err(|error| error.to_string()),
                held: BTreeMap::new(),
                lowest_typed: 48,
            }))
        }),
    )
}
