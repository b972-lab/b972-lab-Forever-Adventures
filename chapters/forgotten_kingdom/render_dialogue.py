"""Render Bellward media through the existing chapter-authoring pipeline."""

from chapter_media import generate
from neural_voice import PRONUNCIATION

if __name__ == "__main__":
    PRONUNCIATION["Nella"] = "[Nella](/ˈnɛlə/)"
    generate("forgotten_kingdom")
