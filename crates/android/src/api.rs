//! The engine's API for the app: one JSON request in, one JSON reply out. Replies carry
//! either the result or `{"error": "…"}`. Paths are absolute paths in the app's storage.
//!
//! | `op` | Request | Reply |
//! |---|---|---|
//! | `init` | — | `{ "ocr": bool, "version": "…" }` |
//! | `cancel` | — | `{}` (stops the job that is running) |
//! | `page_count` | `file` | `{ "pages": n }` |
//! | `run_tool` | `tool`, `files`, `options` (strings) | `{ "message", "outputs", "text"?, "failures"? }` |
//! | `convert` | `files`, `to`, `preset`?, `out_dir`? | `{ "results": [{ "input", "status", "output"?, "error"? }] }` |
//! | `pages` | `file`, `action`, `pages` ("1-3, 7") | like `run_tool` |

use std::path::PathBuf;
use std::sync::{Arc, Mutex, OnceLock};

use serde_json::{Value, json};
use swirvo_core::{CancelToken, Preset};
use swirvo_jobs::args::ToolArgs;
use swirvo_jobs::tools::{PageOp, Tool, ToolResult, run_page_op, run_tool_with};
use swirvo_jobs::{JobEvent, Options, Toolkit};

/// Phones have many cores but little memory: two files at a time.
const PHONE_JOBS: usize = 2;

/// Handle one request. Never panics past this point: a panic becomes an error reply.
pub fn handle(request: &[u8]) -> Vec<u8> {
    let reply = match serde_json::from_slice::<Value>(request) {
        Ok(req) => std::panic::catch_unwind(|| dispatch(&req))
            .unwrap_or_else(|_| Err("the engine stopped unexpectedly".into()))
            .unwrap_or_else(|e| json!({ "error": e })),
        Err(e) => json!({ "error": format!("bad request: {e}") }),
    };
    serde_json::to_vec(&reply).unwrap_or_else(|_| br#"{"error":"bad reply"}"#.to_vec())
}

fn dispatch(req: &Value) -> Result<Value, String> {
    match str_of(req, "op").unwrap_or("") {
        "init" => init(),
        "cancel" => {
            if let Some(t) = lock_current().as_ref() {
                t.cancel();
            }
            Ok(json!({}))
        }
        "page_count" => {
            let file = path_of(req, "file")?;
            let n = swirvo_jobs::tools::pdf_page_count(&file).ok_or("can't read this PDF")?;
            Ok(json!({ "pages": n }))
        }
        "run_tool" => run_tool(req),
        "convert" => convert(req),
        "pages" => pages(req),
        other => Err(format!("unknown op '{other}'")),
    }
}

fn toolkit() -> Result<&'static Toolkit, String> {
    static TK: OnceLock<Result<Toolkit, String>> = OnceLock::new();
    TK.get_or_init(|| Toolkit::new().map_err(|e| e.to_string()))
        .as_ref()
        .map_err(Clone::clone)
}

fn init() -> Result<Value, String> {
    let s = swirvo_jobs::settings::current();
    if s.jobs == 0 {
        let mut phone = (*s).clone();
        phone.jobs = PHONE_JOBS;
        // Not fatal: the defaults still work, just with more files at once.
        let _ = swirvo_jobs::settings::save(&phone);
    }
    toolkit()?;
    Ok(json!({
        "ocr": swirvo_engines::ocr::available(),
        "version": env!("CARGO_PKG_VERSION"),
    }))
}

/// The job running now, so `cancel` can stop it.
static CURRENT: Mutex<Option<Arc<CancelToken>>> = Mutex::new(None);

fn lock_current() -> std::sync::MutexGuard<'static, Option<Arc<CancelToken>>> {
    CURRENT.lock().unwrap_or_else(|p| p.into_inner())
}

/// A cancel token registered as the current job for as long as it lives.
struct Running(Arc<CancelToken>);

impl Running {
    fn start() -> Running {
        let t = Arc::new(CancelToken::new());
        *lock_current() = Some(t.clone());
        Running(t)
    }
}

impl Drop for Running {
    fn drop(&mut self) {
        let mut cur = lock_current();
        if cur.as_ref().is_some_and(|t| Arc::ptr_eq(t, &self.0)) {
            *cur = None;
        }
    }
}

fn str_of<'a>(v: &'a Value, key: &str) -> Option<&'a str> {
    v.get(key).and_then(Value::as_str)
}

fn path_of(v: &Value, key: &str) -> Result<PathBuf, String> {
    str_of(v, key)
        .filter(|s| !s.is_empty())
        .map(PathBuf::from)
        .ok_or_else(|| format!("`{key}` is required"))
}

fn files_of(v: &Value) -> Result<Vec<PathBuf>, String> {
    let files: Vec<PathBuf> = v
        .get("files")
        .and_then(Value::as_array)
        .map(|a| {
            a.iter()
                .filter_map(Value::as_str)
                .map(PathBuf::from)
                .collect()
        })
        .unwrap_or_default();
    if files.is_empty() {
        return Err("no files".into());
    }
    Ok(files)
}

fn reply(r: ToolResult) -> Value {
    let mut v = json!({ "message": r.message, "outputs": r.outputs });
    if let Some(text) = r.clipboard {
        v["text"] = Value::String(text);
    }
    if !r.failures.is_empty() {
        v["failures"] = Value::Array(
            r.failures
                .iter()
                .map(|(f, e)| json!({ "path": f, "error": e }))
                .collect(),
        );
    }
    v
}

fn run_tool(req: &Value) -> Result<Value, String> {
    let tk = toolkit()?;
    let id = str_of(req, "tool").ok_or("`tool` is required")?;
    let tool = Tool::from_id(id).ok_or_else(|| format!("unknown tool '{id}'"))?;
    let files = files_of(req)?;
    let mut args = ToolArgs::new();
    if let Some(o) = req.get("options").and_then(Value::as_object) {
        for (k, v) in o {
            let v = match v {
                Value::String(s) => s.clone(),
                Value::Null => continue,
                other => other.to_string(),
            };
            args.insert(k.clone(), v);
        }
    }
    let job = Running::start();
    let r = run_tool_with(tk, tool, &files, &args, &job.0).map_err(|e| e.to_string())?;
    Ok(reply(r))
}

fn convert(req: &Value) -> Result<Value, String> {
    let tk = toolkit()?;
    let files = files_of(req)?;
    let to = str_of(req, "to").ok_or("`to` is required")?;
    let to_id = tk
        .registry
        .find(to)
        .ok_or_else(|| format!("unknown format '{to}'"))?;
    let preset = str_of(req, "preset")
        .unwrap_or("balanced")
        .parse::<Preset>()?;
    let out_dir = str_of(req, "out_dir").map(PathBuf::from);
    if let Some(o) = &out_dir {
        std::fs::create_dir_all(o).map_err(|e| format!("can't create the folder: {e}"))?;
    }
    let opts = Options {
        preset,
        out_dir,
        jobs: PHONE_JOBS,
        ..Options::default()
    };
    let rows = Mutex::new(Vec::new());
    let job = Running::start();
    swirvo_jobs::convert(tk, &files, to_id, &opts, &job.0, &|ev| {
        let row = match ev {
            JobEvent::Done {
                index,
                input,
                output,
                ..
            } => (
                *index,
                json!({ "input": input, "status": "done", "output": output }),
            ),
            JobEvent::Failed {
                index,
                input,
                error,
            } => (
                *index,
                json!({ "input": input, "status": "failed", "error": error }),
            ),
            JobEvent::Skipped {
                index,
                input,
                reason,
            } => (
                *index,
                json!({ "input": input, "status": "skipped", "error": reason }),
            ),
        };
        rows.lock().unwrap_or_else(|p| p.into_inner()).push(row);
    });
    let mut rows = rows.into_inner().unwrap_or_else(|p| p.into_inner());
    rows.sort_by_key(|r| r.0);
    Ok(json!({ "results": rows.into_iter().map(|r| r.1).collect::<Vec<_>>() }))
}

fn pages(req: &Value) -> Result<Value, String> {
    let tk = toolkit()?;
    let file = path_of(req, "file")?;
    let op = match str_of(req, "action").unwrap_or("") {
        "rotate" => PageOp::Rotate,
        "delete" => PageOp::Delete,
        "extract" => PageOp::Extract,
        "split" => PageOp::Split,
        "images-jpg" => PageOp::Images {
            png: false,
            dpi: 150,
        },
        "images-png" => PageOp::Images {
            png: true,
            dpi: 150,
        },
        other => return Err(format!("unknown page action '{other}'")),
    };
    let count = swirvo_jobs::tools::pdf_page_count(&file).ok_or("can't read this PDF")?;
    let spec = str_of(req, "pages").ok_or("`pages` is required")?;
    let pages = swirvo_jobs::pages::parse(spec, count)?;
    let job = Running::start();
    let r = run_page_op(tk, &file, op, &pages, &job.0).map_err(|e| e.to_string())?;
    Ok(reply(r))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn call(v: Value) -> Value {
        let out = handle(v.to_string().as_bytes());
        serde_json::from_slice(&out).expect("json reply")
    }

    #[test]
    fn bad_requests_become_errors() {
        let v: Value = serde_json::from_slice(&handle(b"not json")).expect("json");
        assert!(
            v["error"]
                .as_str()
                .is_some_and(|e| e.starts_with("bad request"))
        );
        assert!(call(json!({ "op": "nope" }))["error"].is_string());
        assert!(call(json!({ "op": "run_tool", "tool": "pdf-merge" }))["error"].is_string());
    }

    #[test]
    fn text_to_pdf_then_merge_and_count() {
        let dir = tempfile::tempdir().expect("tempdir");
        let a = dir.path().join("a.txt");
        let b = dir.path().join("b.txt");
        std::fs::write(&a, "first page").expect("write");
        std::fs::write(&b, "second page").expect("write");
        let r = call(json!({ "op": "convert", "files": [a, b], "to": "pdf" }));
        let outs: Vec<String> = r["results"]
            .as_array()
            .expect("results")
            .iter()
            .map(|row| {
                assert_eq!(row["status"], "done", "{row}");
                row["output"].as_str().expect("output").to_string()
            })
            .collect();
        assert_eq!(outs.len(), 2);
        let m = call(json!({ "op": "run_tool", "tool": "pdf-merge", "files": outs }));
        let merged = m["outputs"][0].as_str().expect("merged output");
        let n = call(json!({ "op": "page_count", "file": merged }));
        assert_eq!(n["pages"], 2, "{m}");
    }
}
