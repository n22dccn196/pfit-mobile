// Uncalibrated DMA action and element only, on the fixed AndroidControl
// fixture.
#include <algorithm>
#include <cmath>
#include <fstream>
#include <iostream>
#include <string>
#include <vector>
using namespace std;
int number(ifstream &in, int maxValue) {
  int x;
  if (!in.read((char *)&x, 4) || x < 0 || x > maxValue)
    throw runtime_error("invalid header");
  return x;
}
int main(int argc, char **argv) {
  if (argc != 3)
    return 1;
  ifstream head(argv[1], ios::binary), hidden(argv[2], ios::binary);
  for (int task = 0; task < 2; task++) {
    int slot = number(head, 5500), count = number(head, 64);
    hidden.seekg(slot * 2048 * 4);
    float x[2048], row[2048];
    if (!hidden.read((char *)x, sizeof x) || count == 0) {
      cerr << "invalid hidden slot or empty candidate table: task=" << task << " slot=" << slot << " count=" << count << endl;
      return 2;
    }
    vector<string> labels;
    vector<double> scores;
    int best = -1;
    for (int i = 0; i < count; i++) {
      char label[33] = {};
      if (!head.read(label, 32))
        return 3;
      labels.emplace_back(label);
      int variants = number(head, 16);
      if (!variants)
        return 4;
      double peak = -INFINITY;
      while (variants--) {
        if (!head.read((char *)row, sizeof row))
          return 5;
        double s = 0;
        for (int j = 0; j < 2048; j++)
          s += x[j] * row[j];
        if (!isfinite(s))
          return 6;
        peak = max(peak, s);
      }
      scores.push_back(peak);
      if (labels.back() != "status" && (best < 0 || peak > scores[best]))
        best = i;
    }
    if (best < 0)
      return 7;
    double sum = 0;
    for (double s : scores)
      sum += exp(s - scores[best]);
    cout << (task ? "target" : "action") << " " << labels[best] << " "
         << 1 / sum << endl;
  }
}
