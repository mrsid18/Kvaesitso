#!/usr/bin/env python3
"""Writes a line on what each of your apps is for, so the launcher can find them by what they do."""

import argparse
import json
import os
import sys
import urllib.error
import urllib.request

KEY_VARIABLE = "DESCRIBE_APPS_API_KEY"
MAX_LENGTH = 200

PROMPT = """You get Android apps, one per line: the package name, sometimes followed by a tab and the app's name.
For each, write one plain line of fewer than 15 words saying what a person uses it for. Use the words someone
would search their phone with. Don't start with the app's name.
Answer with only a JSON object that maps each package name to its line. Leave out a package you don't
recognise rather than guessing."""

HELP = f"""
The input has one app per line, "package<TAB>name" or only the package name. To list the apps of a phone
that have an icon in the launcher:

  adb shell cmd package query-activities --brief \\
      -a android.intent.action.MAIN -c android.intent.category.LAUNCHER \\
      | grep / | cut -d/ -f1 | tr -d ' ' | sort -u > apps.txt

Then, with an OpenAI-style API such as Ollama's:

  %(prog)s --url http://localhost:11434/v1 --model MODEL apps.txt

Descriptions already in the output file are kept, so after installing apps run it again, or edit the file
by hand. Copy it to the phone and import it in the launcher's settings. A key, if the API needs one, is
read from the environment variable {KEY_VARIABLE}.
"""


def read_apps(lines):
    """Package names with their names, or None, in the order given."""
    apps = {}
    for line in lines:
        package, _, label = line.strip().partition("\t")
        package = package.strip().removeprefix("package:")
        if package:
            apps[package] = label.strip() or None
    return apps


def parse_reply(reply, requested):
    """The descriptions in a model's reply, only of the requested packages. Raises ValueError."""
    reply = reply.rpartition("</think>")[2]
    start, end = reply.find("{"), reply.rfind("}")
    if start < 0 or end < start:
        raise ValueError("no JSON object in the reply")
    found = json.loads(reply[start : end + 1])
    descriptions = {}
    for package, text in found.items():
        if package in requested and isinstance(text, str) and text.split():
            descriptions[package] = " ".join(text.split())[:MAX_LENGTH]
    return descriptions


def ask(url, model, apps):
    content = "\n".join(f"{package}\t{label}" if label else package for package, label in apps.items())
    body = {
        "model": model,
        "temperature": 0.2,
        "messages": [{"role": "system", "content": PROMPT}, {"role": "user", "content": content}],
    }
    headers = {"Content-Type": "application/json", "User-Agent": "describe-apps"}
    request = urllib.request.Request(url.rstrip("/") + "/chat/completions", json.dumps(body).encode(), headers)
    key = os.environ.get(KEY_VARIABLE)
    if key:
        # Unredirected, so that the key doesn't follow to another server
        request.add_unredirected_header("Authorization", f"Bearer {key}")
    with urllib.request.urlopen(request, timeout=600) as response:
        answer = json.load(response)
    try:
        return answer["choices"][0]["message"]["content"] or ""
    except (KeyError, IndexError, TypeError):
        raise ValueError("the answer is not a chat completion")


def load(path):
    try:
        with open(path, encoding="utf-8") as file:
            descriptions = json.load(file)
    except FileNotFoundError:
        return {}
    except ValueError:
        sys.exit(f"{path} is not JSON. Fix or remove it.")
    if not isinstance(descriptions, dict) or not all(isinstance(v, str) for v in descriptions.values()):
        sys.exit(f"{path} is not an object of package names and descriptions. Fix or remove it.")
    return descriptions


def save(path, descriptions):
    with open(path + ".tmp", "w", encoding="utf-8") as file:
        json.dump(descriptions, file, ensure_ascii=False, indent=2, sort_keys=True)
        file.write("\n")
    os.replace(path + ".tmp", path)


def main():
    parser = argparse.ArgumentParser(
        description=__doc__, epilog=HELP, formatter_class=argparse.RawDescriptionHelpFormatter
    )
    parser.add_argument("apps", nargs="?", help="file with the apps, standard input if left out")
    parser.add_argument("--url", required=True, help="base URL of the API, such as http://localhost:11434/v1")
    parser.add_argument("--model", required=True, help="chat model that writes the descriptions")
    parser.add_argument("-o", "--output", default="app_descriptions.json", help="default: %(default)s")
    parser.add_argument("--batch", type=int, default=20, help="apps per request, default: %(default)s")
    args = parser.parse_args()
    if args.batch < 1:
        parser.error("--batch must be at least 1")
    if not args.url.startswith(("http://", "https://")):
        parser.error("--url must start with http:// or https://")

    if args.apps:
        with open(args.apps, encoding="utf-8") as file:
            apps = read_apps(file)
    else:
        apps = read_apps(sys.stdin)
    if not apps:
        sys.exit("No apps in the input.")

    descriptions = load(args.output)
    missing = [package for package in apps if package not in descriptions]
    for start in range(0, len(missing), args.batch):
        batch = {package: apps[package] for package in missing[start : start + args.batch]}
        print(f"{start + len(batch)}/{len(missing)}", file=sys.stderr)
        try:
            found = parse_reply(ask(args.url, args.model, batch), batch)
        except urllib.error.HTTPError as error:
            sys.exit(f"The API answered {error.code}: {error.read(500).decode(errors='replace')}")
        except OSError as error:
            sys.exit(f"Can't reach the API: {error}")
        except ValueError as error:
            print(f"Skipped these, {error}", file=sys.stderr)
            continue
        descriptions.update(found)
        # After each batch, so that stopping halfway keeps what is done
        save(args.output, descriptions)

    save(args.output, descriptions)
    left = [package for package in apps if package not in descriptions]
    print(f"{len(descriptions)} descriptions in {args.output}", file=sys.stderr)
    if left:
        print(f"None for {len(left)}, run again or add them by hand: {', '.join(left)}", file=sys.stderr)


if __name__ == "__main__":
    main()
