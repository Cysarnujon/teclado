#!/usr/bin/env python3
"""Build a compact, offline Unicode 18.0 character catalog from official UCD files."""
import argparse
import bisect
import gzip
import io
import os
import unicodedata

def parse_ranges(path):
    ranges=[]
    with open(path, encoding="utf-8") as f:
        for raw in f:
            line=raw.split("#",1)[0].strip()
            if not line:
                continue
            left, value = [part.strip() for part in line.split(";",1)]
            if ".." in left:
                first,last=(int(x,16) for x in left.split(".."))
            else:
                first=last=int(left,16)
            ranges.append((first,last,value))
    ranges.sort()
    return ranges,[r[0] for r in ranges]

def lookup(ranges, starts, cp, default):
    i=bisect.bisect_right(starts,cp)-1
    if i>=0 and ranges[i][0] <= cp <= ranges[i][1]:
        return ranges[i][2]
    return default

def generated_name(label, cp):
    try:
        return unicodedata.name(chr(cp))
    except ValueError:
        pass
    normalized=label.strip().upper()
    special={
        "CJK IDEOGRAPH":"CJK UNIFIED IDEOGRAPH",
        "CJK COMPATIBILITY IDEOGRAPH":"CJK COMPATIBILITY IDEOGRAPH",
        "TANGUT IDEOGRAPH":"TANGUT IDEOGRAPH",
        "NUSHU CHARACTER":"NUSHU CHARACTER",
        "KHITAN SMALL SCRIPT CHARACTER":"KHITAN SMALL SCRIPT CHARACTER",
        "PRIVATE USE":"PRIVATE USE",
    }
    return f"{special.get(normalized, normalized)}-{cp:04X}"

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("--unicode-data",required=True)
    parser.add_argument("--blocks",required=True)
    parser.add_argument("--scripts",required=True)
    parser.add_argument("--name-aliases",required=True)
    parser.add_argument("--output",required=True)
    args=parser.parse_args()

    block_ranges,block_starts=parse_ranges(args.blocks)
    script_ranges,script_starts=parse_ranges(args.scripts)
    aliases={}
    with open(args.name_aliases,encoding="utf-8") as f:
        for raw in f:
            line=raw.split("#",1)[0].strip()
            if not line:
                continue
            parts=[p.strip() for p in line.split(";")]
            if len(parts)>=3 and parts[2]=="control":
                aliases.setdefault(int(parts[0],16),parts[1])

    os.makedirs(os.path.dirname(args.output) or ".",exist_ok=True)
    count=0
    pending=None
    with open(args.unicode_data,encoding="utf-8") as source, open(args.output,"wb") as compressed:
        with gzip.GzipFile(fileobj=compressed,mode="wb",compresslevel=9,mtime=0) as gz:
            out=io.TextIOWrapper(gz,encoding="utf-8",newline="\n")
            out.write("# Unicode 18.0.0; codepoint<TAB>name<TAB>general_category<TAB>block<TAB>script\n")

            def emit(cp,name,category):
                nonlocal count
                # Private-use (Co) code points are valid Unicode values and remain searchable.
                # Surrogates (Cs) are UTF-16 code units, not standalone Unicode scalar values.
                if category=="Cn" or category=="Cs":
                    return
                if name=="<control>":
                    name=aliases.get(cp,f"CONTROL-{cp:04X}")
                block=lookup(block_ranges,block_starts,cp,"No_Block")
                script=lookup(script_ranges,script_starts,cp,"Unknown")
                out.write(f"{cp:04X}\t{name}\t{category}\t{block}\t{script}\n")
                count+=1

            for raw in source:
                fields=raw.rstrip("\n").split(";")
                if len(fields)<3:
                    continue
                cp=int(fields[0],16)
                name=fields[1]
                category=fields[2]
                if name.endswith(", First>"):
                    pending=(cp,name[1:name.index(",")],category)
                    continue
                if name.endswith(", Last>") and pending:
                    first,label,first_category=pending
                    for value in range(first,cp+1):
                        emit(value,generated_name(label,value),first_category)
                    pending=None
                    continue
                emit(cp,name,category)
            out.flush()
            out.detach()
    print(f"Unicode 18.0 catalog: {count} assigned code points -> {args.output}")

if __name__=="__main__":
    main()
