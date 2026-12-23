#![cfg(target_os = "android")]
mod system;

use eframe::egui::{self, pos2, vec2, Color32, RichText, Rounding, Stroke};
use std::time::{Duration, Instant};
use winit::platform::android::{activity::AndroidApp, EventLoopBuilderExtAndroid};

const ORANGE: Color32 = Color32::from_rgb(255, 179, 71);
const TIMERS: [(u64, &str); 4] = [(0, "Mati"), (15, "15 menit"), (30, "30 menit"), (60, "60 menit")];
const TIPS: [&str; 4] = [
    "Geser slider: kiri redup, kanan terang. Coba sekarang.",
    "Ketuk salah satu preset.",
    "Coba Filter hangat, enak buat malam.",
    "Ketuk Nyalakan buat mengaktifkan.",
];

#[no_mangle]
fn android_main(app: AndroidApp) {
    system::init(app.vm_as_ptr() as usize, app.activity_as_ptr() as usize);
    let mut opt = eframe::NativeOptions::default();
    opt.event_loop_builder = Some(Box::new(move |b| {
        b.with_android_app(app);
    }));
    let _ = eframe::run_native("Screen Dimmer", opt, Box::new(|_| Ok(Box::new(App::new()))));
}

struct App { level: u32, warm: bool, dark: bool, timer: usize, step: usize, toast: (String, Instant), born: Instant }

impl App {
    fn new() -> Self {
        let old = Instant::now() - Duration::from_secs(10);
        App { level: 65, warm: false, dark: true, timer: 0, step: 0, toast: (String::new(), old), born: Instant::now() }
    }
    fn note(&mut self, text: impl Into<String>) { self.toast = (text.into(), Instant::now()); }
    fn done(&mut self, n: usize) { if self.step == n { self.step += 1; } }
    fn apply(&self) {
        if system::is_on() { system::show(self.level, self.warm, TIMERS[self.timer].0); }
    }
    fn mark(&self, ui: &egui::Ui, n: usize, r: &egui::Response) {
        if self.step == n {
            let t = ui.input(|i| i.time) as f32;
            ui.painter().rect_stroke(r.rect.expand(4.0 + (t * 4.0).sin().abs() * 3.0), 14.0, Stroke::new(3.0, ORANGE));
        }
    }
}

fn big(ui: &mut egui::Ui, text: &str) -> egui::Response {
    ui.add_sized([ui.available_width(), 52.0], egui::Button::new(RichText::new(text).size(17.0)).rounding(Rounding::same(16.0)))
}

fn logo(p: &egui::Painter, c: egui::Pos2, r: f32, bg: Color32) {
    p.circle_filled(c, r, ORANGE);
    p.circle_filled(c + vec2(r * 0.45, -r * 0.35), r * 0.8, bg);
}

impl eframe::App for App {
    fn update(&mut self, ctx: &egui::Context, _: &mut eframe::Frame) {
        ctx.set_visuals(if self.dark { egui::Visuals::dark() } else { egui::Visuals::light() });
        ctx.request_repaint_after(Duration::from_millis(33));
        let age = self.born.elapsed().as_secs_f32();

        egui::CentralPanel::default().show(ctx, |ui| {
            let bg = ui.visuals().panel_fill;
            if age < 1.8 {
                let c = ui.max_rect().center();
                logo(ui.painter(), c + vec2(0.0, (age * 3.0).sin() * 8.0), 60.0, bg);
                let start = c + vec2(-90.0, 130.0);
                ui.painter().line_segment([start, start + vec2(180.0 * age / 1.8, 0.0)], Stroke::new(6.0, ORANGE));
                return;
            }
            ui.spacing_mut().item_spacing.y = 14.0;
            ui.add_space(36.0);
            ui.horizontal(|ui| {
                ui.label(RichText::new("Screen Dimmer").size(22.0).strong());
                ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                    if ui.add_sized([44.0, 44.0], egui::Button::new("?")).clicked() { self.step = 0; }
                    let (rect, r) = ui.allocate_exact_size(vec2(44.0, 44.0), egui::Sense::click());
                    let c = rect.center();
                    if self.dark {
                        logo(ui.painter(), c, 12.0, bg);
                    } else {
                        ui.painter().circle_filled(c, 7.0, ORANGE);
                        for i in 0..8 {
                            let d = egui::Vec2::angled(i as f32 * std::f32::consts::TAU / 8.0);
                            ui.painter().line_segment([c + d * 11.0, c + d * 16.0], Stroke::new(3.0, ORANGE));
                        }
                    }
                    if r.clicked() {
                        self.dark = !self.dark;
                        self.note(if self.dark { "Tema gelap aktif" } else { "Tema terang aktif" });
                    }
                });
            });

            let (rect, _) = ui.allocate_exact_size(vec2(ui.available_width(), 180.0), egui::Sense::hover());
            let shown = ctx.animate_value_with_time(egui::Id::new("ring"), self.level as f32, 0.3);
            let c = rect.center();
            for i in 0..100 {
                let d = egui::Vec2::angled((i as f32 / 100.0 - 0.25) * std::f32::consts::TAU);
                let col = if (i as f32) < shown { ORANGE } else { ui.visuals().faint_bg_color };
                ui.painter().line_segment([c + d * 70.0, c + d * 86.0], Stroke::new(4.0, col));
            }
            ui.painter().text(c, egui::Align2::CENTER_CENTER, format!("{}%", self.level), egui::FontId::proportional(36.0), ui.visuals().strong_text_color());

            ui.spacing_mut().slider_width = ui.available_width() - 60.0;
            ui.spacing_mut().interact_size.y = 36.0;
            let r = ui.add(egui::Slider::new(&mut self.level, 10..=100));
            self.mark(ui, 0, &r);
            if r.drag_stopped() || (r.changed() && !r.dragged()) { self.done(0); self.apply(); }

            let row = ui.columns(3, |cols| {
                let mut all: Option<egui::Response> = None;
                for (i, (name, v)) in [("Malam", 25), ("Baca", 50), ("Terang", 100)].into_iter().enumerate() {
                    let ui = &mut cols[i];
                    let r = ui.add_sized([ui.available_width(), 48.0], egui::SelectableLabel::new(self.level == v, name));
                    if r.clicked() {
                        self.level = v;
                        self.done(1);
                        self.apply();
                        self.note(format!("Preset {name} dipakai"));
                    }
                    all = Some(match all { Some(a) => a.union(r), None => r });
                }
                all.unwrap()
            });
            self.mark(ui, 1, &row);

            let r = big(ui, if self.warm { "Filter hangat: Nyala" } else { "Filter hangat: Mati" });
            self.mark(ui, 2, &r);
            if r.clicked() {
                self.warm = !self.warm;
                self.done(2);
                self.apply();
                self.note(if self.warm { "Filter hangat nyala" } else { "Filter hangat mati" });
            }

            if big(ui, &format!("Timer: {}", TIMERS[self.timer].1)).clicked() {
                self.timer = (self.timer + 1) % TIMERS.len();
                self.apply();
                self.note(format!("Timer: {}", TIMERS[self.timer].1));
            }

            let on = system::is_on();
            let r = big(ui, if on { "Matikan" } else { "Nyalakan" });
            self.mark(ui, 3, &r);
            if r.clicked() {
                if on {
                    system::hide();
                    self.note("Screen Dimmer dimatikan");
                } else if !system::can_overlay() {
                    system::ask_overlay();
                    self.note("Izinkan dulu, lalu ketuk Nyalakan lagi");
                } else {
                    system::show(self.level, self.warm, TIMERS[self.timer].0);
                    system::notify(&format!("Aktif, kecerahan {}%", self.level));
                    self.done(3);
                    self.note("Screen Dimmer aktif");
                    system::ask_notification();
                }
            }

            if self.step < TIPS.len() {
                ui.group(|ui| {
                    ui.label(format!("Langkah {} dari 4", self.step + 1));
                    ui.label(RichText::new(TIPS[self.step]).strong());
                    if ui.button("Lewati tutorial").clicked() { self.step = TIPS.len(); }
                });
            }
        });

        let t = self.toast.1.elapsed().as_secs_f32();
        if t < 2.5 {
            let y = 40.0 * (t * 5.0).min(1.0) - 4.0;
            egui::Area::new(egui::Id::new("toast")).fixed_pos(pos2(16.0, y)).show(ctx, |ui| {
                egui::Frame::popup(ui.style()).show(ui, |ui| ui.label(&self.toast.0));
            });
        }
    }
}
