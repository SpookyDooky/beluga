#!/usr/bin/env python3
"""
Generates random product pages into files/, for the test server's --directory option. The same seed always generates
the same pages, so test results can be compared between runs.

Usage: python3 generate_files.py [--count 500] [--seed 42]
"""
import argparse
import random
from html import escape
from pathlib import Path

ADJECTIVES = ["Classic", "Compact", "Deluxe", "Ergonomic", "Lightweight", "Modern", "Portable", "Premium", "Rugged",
              "Sleek", "Smart", "Vintage", "Wireless", "Durable", "Eco-friendly"]
MATERIALS = ["Bamboo", "Carbon", "Ceramic", "Cotton", "Glass", "Leather", "Linen", "Oak", "Steel", "Wool"]
PRODUCTS = ["Backpack", "Chair", "Desk Lamp", "Headphones", "Jacket", "Kettle", "Keyboard", "Mug", "Notebook",
            "Speaker", "Sunglasses", "Table", "Watch", "Water Bottle", "Wallet"]
CATEGORIES = ["home", "office", "outdoor", "kitchen", "electronics", "fashion"]
COLORS = ["Black", "Blue", "Green", "Grey", "Red", "White", "Yellow"]
CURRENCIES = ["EUR", "USD", "GBP"]
DESCRIPTION_SENTENCES = [
    "Made for everyday use and built to last.",
    "Its minimal design fits in any room.",
    "Easy to clean and simple to maintain.",
    "A favourite among our customers for years.",
    "Designed with comfort and durability in mind.",
    "Comes with a two year warranty.",
    "Ships in recyclable packaging.",
    "Available while stocks last.",
    "Pairs well with the rest of the collection.",
    "Tested to handle the toughest conditions.",
]
TAGS = ["new", "sale", "bestseller", "limited", "eco", "gift"]


def generate_page(product_id: int, rng: random.Random) -> str:
    name = f"{rng.choice(ADJECTIVES)} {rng.choice(MATERIALS)} {rng.choice(PRODUCTS)}"
    price = f"{rng.uniform(4.99, 499.99):.2f}"
    currency = rng.choice(CURRENCIES)
    category = rng.choice(CATEGORIES)
    in_stock = rng.random() < 0.8
    description = " ".join(rng.sample(DESCRIPTION_SENTENCES, rng.randint(2, 4)))
    tags = rng.sample(TAGS, rng.randint(0, 3))
    tag_items = "\n".join(f'        <li class="tag" data-tag="{tag}">{tag}</li>' for tag in tags)

    return f"""<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <title>{escape(name)}</title>
</head>
<body>
  <div class="product" id="product-{product_id}" data-sku="SKU-{product_id:05d}" data-category="{category}">
    <h1 class="product-name">{escape(name)}</h1>
    <span class="price" data-currency="{currency}" content="{price}">{price} {currency}</span>
    <span class="stock" data-in-stock="{str(in_stock).lower()}">{"In stock" if in_stock else "Out of stock"}</span>
    <img class="product-image" src="/images/{product_id}.jpg" alt="{escape(name)}" width="400" height="400">
    <p class="description">{escape(description)}</p>
    <ul class="tags">
{tag_items}
    </ul>
    <dl class="specs">
      <dt>Color</dt><dd>{rng.choice(COLORS)}</dd>
      <dt>Weight</dt><dd>{rng.randint(100, 5000)} g</dd>
      <dt>Rating</dt><dd>{rng.uniform(1, 5):.1f}</dd>
    </dl>
    <a class="product-link" href="/product/{product_id}" title="{escape(name)}">View product</a>
  </div>
</body>
</html>
"""


def main() -> None:
    parser = argparse.ArgumentParser(description="Generates random product pages for the test server")
    parser.add_argument("--count", type=int, default=500)
    parser.add_argument("--seed", type=int, default=42)
    arguments = parser.parse_args()

    directory = Path(__file__).parent / "files"
    directory.mkdir(exist_ok=True)
    rng = random.Random(arguments.seed)

    for product_id in range(1, arguments.count + 1):
        (directory / f"product-{product_id}.html").write_text(generate_page(product_id, rng), encoding="utf-8")

    print(f"Generated {arguments.count} pages in {directory}")


if __name__ == "__main__":
    main()
